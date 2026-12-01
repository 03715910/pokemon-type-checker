package com.example.pokemon;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.SigningInfo;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

final class ReleaseSource {
    static final String DOWNLOAD_PAGE = "https://github.com/03715910/pokemon-type-checker/releases/latest";
    private static final String RELEASE_PATH = "/03715910/pokemon-type-checker/releases/";
    private static final String VERSION = "[0-9]+(?:\\.[0-9]+){1,3}";
    private static final int MAX_METADATA_BYTES = 16 * 1024;
    private static final long MAX_APK_BYTES = 100L * 1024 * 1024;

    private ReleaseSource() {}

    static Release latest() throws Exception {
        HttpURLConnection connection = open(new URL(DOWNLOAD_PAGE + "/download/version.json"));
        JSONObject metadata;
        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (data.size() + count > MAX_METADATA_BYTES) throw new IOException("Metadata too large");
                data.write(buffer, 0, count);
            }
            metadata = new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }

        int code = metadata.getInt("latestVersionCode");
        String name = metadata.getString("latestVersionName");
        long size = metadata.getLong("apkSizeBytes");
        String sha = metadata.getString("apkSha256").toLowerCase(Locale.ROOT);
        if (code < 1 || !name.matches(VERSION) || size < 1 || size > MAX_APK_BYTES
                || !sha.matches("[0-9a-f]{64}")) {
            throw new IOException("Invalid release metadata");
        }
        return new Release(code, name, metadata.optString("message"), size, sha);
    }

    static File download(Context context, Release release, AtomicBoolean cancelled) throws Exception {
        File directory = new File(context.getCacheDir(), "updates");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("APK cache unavailable");
        File apk = File.createTempFile("pokemon-", ".apk", directory);
        boolean verified = false;
        try {
            URL url = new URL("https://github.com" + RELEASE_PATH + "download/v" + release.name + "/pokemon.apk");
            HttpURLConnection connection = open(url);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long length = 0;
            try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(apk)) {
                long declared = connection.getContentLengthLong();
                if (declared >= 0 && declared != release.size) throw new IOException("Unexpected APK size");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while (!cancelled.get() && (count = input.read(buffer)) != -1) {
                    length += count;
                    if (length > release.size) throw new IOException("APK exceeds expected size");
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                }
            } finally {
                connection.disconnect();
            }
            if (cancelled.get() || length != release.size || !hex(digest.digest()).equals(release.sha)) {
                throw new IOException("APK download did not pass SHA-256 verification");
            }
            verifyPackage(context, apk, release);
            verified = true;
            return apk;
        } finally {
            if (!verified) apk.delete();
        }
    }

    @SuppressWarnings("deprecation")
    static PackageInfo installed(Context context) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(context.getPackageName(),
                PackageManager.GET_SIGNING_CERTIFICATES);
    }

    @SuppressWarnings("deprecation")
    private static void verifyPackage(Context context, File apk, Release release) throws Exception {
        PackageInfo installed = installed(context);
        PackageInfo archive = context.getPackageManager().getPackageArchiveInfo(
                apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (archive == null || !context.getPackageName().equals(archive.packageName)
                || release.code != archive.getLongVersionCode()
                || release.code <= installed.getLongVersionCode()
                || !release.name.equals(archive.versionName)
                || !sameSigner(installed.signingInfo, archive.signingInfo)) {
            throw new IOException("APK package, version or signer does not match");
        }
    }

    private static boolean sameSigner(SigningInfo installed, SigningInfo archive) {
        if (installed == null || archive == null) return false;
        return installed.getApkContentsSigners().length > 0
                && Arrays.equals(installed.getApkContentsSigners(), archive.getApkContentsSigners());
    }

    private static HttpURLConnection open(URL initial) throws IOException {
        URL url = initial;
        for (int redirects = 0; redirects < 5; redirects++) {
            if (!allowed(url)) throw new IOException("Untrusted release URL");
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setUseCaches(false);
            try {
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) return connection;
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
                    throw new IOException("GitHub HTTP " + status);
                }
                String target = connection.getHeaderField("Location");
                if (target == null) throw new IOException("Missing redirect URL");
                url = new URL(url, target);
            } catch (IOException error) {
                connection.disconnect();
                throw error;
            }
            connection.disconnect();
        }
        throw new IOException("Too many release redirects");
    }

    private static boolean allowed(URL url) {
        if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || (url.getPort() != -1 && url.getPort() != 443)) return false;
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if ("release-assets.githubusercontent.com".equals(host) || "objects.githubusercontent.com".equals(host)) {
            return true;
        }
        return "github.com".equals(host) && url.getPath().matches(RELEASE_PATH
                + "(?:latest/download/version\\.json|download/v" + VERSION + "/(?:version\\.json|pokemon\\.apk))");
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    static final class Release {
        final int code;
        final String name;
        final String message;
        final long size;
        final String sha;

        Release(int code, String name, String message, long size, String sha) {
            this.code = code;
            this.name = name;
            this.message = message;
            this.size = size;
            this.sha = sha;
        }
    }
}
