package com.example.pokemon;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class PokemonCatalog {
    static final String GAMES_EXTRA = "GAMES";
    static final String GAME_EXTRA = "GAME";
    private static PokemonCatalog instance;

    private final List<Game> games;
    private final List<Pokemon> pokemon;

    private PokemonCatalog(List<Game> games, List<Pokemon> pokemon) {
        this.games = games;
        this.pokemon = pokemon;
    }

    static synchronized PokemonCatalog get(Context context) {
        if (instance == null) {
            try (InputStream input = context.getAssets().open("pokedex.json")) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int length;
                while ((length = input.read(buffer)) != -1) {
                    bytes.write(buffer, 0, length);
                }
                JSONObject root = new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
                List<Game> games = new ArrayList<>();
                Map<String, Game> gamesById = new HashMap<>();
                JSONArray gameRows = root.getJSONArray("games");
                for (int i = 0; i < gameRows.length(); i++) {
                    JSONObject row = gameRows.getJSONObject(i);
                    Game game = new Game(row.getString("id"), row.getString("name"));
                    games.add(game);
                    gamesById.put(game.id, game);
                }
                List<Pokemon> pokemon = new ArrayList<>();
                JSONArray pokemonRows = root.getJSONArray("pokemon");
                for (int i = 0; i < pokemonRows.length(); i++) {
                    pokemon.add(new Pokemon(pokemonRows.getJSONObject(i), gamesById));
                }
                instance = new PokemonCatalog(Collections.unmodifiableList(games),
                        Collections.unmodifiableList(pokemon));
            } catch (IOException | JSONException error) {
                Log.e("PokemonCatalog", "Could not load the bundled Pokédex", error);
                return new PokemonCatalog(Collections.emptyList(), Collections.emptyList());
            }
        }
        return instance;
    }

    List<Game> games() {
        return games;
    }

    Set<Game> gamesForIds(Collection<String> ids) {
        Set<Game> result = new LinkedHashSet<>();
        for (Game game : games) {
            if (ids.contains(game.id)) result.add(game);
        }
        return result;
    }

    static ArrayList<String> idsForGames(Collection<Game> games) {
        ArrayList<String> ids = new ArrayList<>(games.size());
        for (Game game : games) ids.add(game.id);
        return ids;
    }

    List<Pokemon> pokemonIn(Set<Game> selectedGames) {
        if (selectedGames.isEmpty()) return pokemon;
        List<Pokemon> result = new ArrayList<>();
        for (Pokemon entry : pokemon) {
            if (!Collections.disjoint(entry.games, selectedGames)) result.add(entry);
        }
        return result;
    }

    static String normalize(String name) {
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC)
                .trim().toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char character = normalized.charAt(i);
            result.append(character >= 'ぁ' && character <= 'ゖ'
                    ? (char) (character + 0x60) : character);
        }
        return result.toString();
    }

    static final class Game {
        final String id;
        final String name;

        Game(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    static final class Pokemon {
        final String name;
        private final String searchName;
        private final String regionalName;
        final int number;
        final String type1;
        final String type2;
        final int evolutionChain;
        final List<Game> games;

        Pokemon(JSONObject row, Map<String, Game> gamesById) throws JSONException {
            name = row.getString("名前");
            searchName = normalize(name);
            regionalName = regionalName(searchName);
            number = row.getInt("図鑑番号");
            type1 = row.getString("タイプ1");
            type2 = row.isNull("タイプ2") ? null : row.getString("タイプ2");
            evolutionChain = row.getInt("種類");
            List<Game> listedGames = new ArrayList<>();
            JSONArray gameIds = row.getJSONArray("作品");
            for (int i = 0; i < gameIds.length(); i++) {
                Game game = gamesById.get(gameIds.getString(i));
                if (game != null) listedGames.add(game);
            }
            games = Collections.unmodifiableList(listedGames);
        }

        boolean matches(String query, int queryNumber) {
            return queryNumber > 0 ? number == queryNumber
                    : searchName.contains(query) || regionalName.contains(query);
        }

        boolean isNamed(String query) {
            return searchName.equals(query) || regionalName.equals(query);
        }

        private static String regionalName(String name) {
            int formStart = name.indexOf('(');
            if (formStart < 0) return "";
            String species = name.substring(0, formStart);
            String form = name.substring(formStart + 1);
            for (String region : new String[] {"アローラ", "ガラル", "ヒスイ", "パルデア"}) {
                if (form.equals(region + "ノスガタ)")) return region + species;
            }
            return "";
        }
    }

    static int nationalNumber(String query) {
        String digits = query.startsWith("#") ? query.substring(1).trim() : query;
        if (digits.isEmpty() || digits.length() > 4) return -1;
        for (int i = 0; i < digits.length(); i++) {
            if (digits.charAt(i) < '0' || digits.charAt(i) > '9') return -1;
        }
        return Integer.parseInt(digits);
    }
}
