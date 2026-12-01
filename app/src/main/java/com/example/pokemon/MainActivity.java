package com.example.pokemon;

import android.content.Context; // Context をインポート
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable; // Editable をインポート
import android.text.TextWatcher; // TextWatcher をインポート
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager; // InputMethodManager をインポート
import android.widget.AutoCompleteTextView; // AutoCompleteTextView をインポート
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Toast; // Toast をインポート

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.pokemon.PokemonCatalog.Game;
import com.example.pokemon.PokemonCatalog.Pokemon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    // --- UIコンポーネント ---
    private FrameLayout selectedType1Container, selectedType2Container;
    private ImageView selectedType1Image, selectedType2Image;
    private ImageButton clearType1Button, clearType2Button;
    private GridLayout typeGrid;
    private Button searchButton; // 相性検索ボタン
    private AutoCompleteTextView pokemonSearchAutoCompleteTextView;
    private Button pokemonSearchButton;
    private Button gameFilterButton;
    private AppUpdater updater;

    private static final String SELECTED_TYPES = "selectedTypes";
    private static final String LEGACY_SELECTED_GAME = "selectedGame";
    private static final String SELECTED_GAMES = "selectedGames";
    private PokemonCatalog catalog;
    private Set<Game> selectedGames;
    private List<Pokemon> filteredPokemon;

    // --- データ ---
    // 選択中のタイプ
    private final List<String> selectedTypes = new ArrayList<>();
    // 全タイプリスト
    private final List<String> allPokemonTypes = Arrays.asList(
            "ノーマル", "ほのお", "みず", "でんき", "くさ", "こおり", "かくとう", "どく",
            "じめん", "ひこう", "エスパー", "むし", "いわ", "ゴースト", "ドラゴン", "あく",
            "はがね", "フェアリー"
    );
    // タイプ名 -> ファイル名 Map
    private final Map<String, String> typeFileNameMap = new HashMap<String, String>() {{
        put("ノーマル", "normal"); put("ほのお", "fire"); put("みず", "water");
        put("でんき", "electric"); put("くさ", "grass"); put("こおり", "ice");
        put("かくとう", "fighting"); put("どく", "poison"); put("じめん", "ground");
        put("ひこう", "flying"); put("エスパー", "psychic"); put("むし", "bug");
        put("いわ", "rock"); put("ゴースト", "ghost"); put("ドラゴン", "dragon");
        put("あく", "dark"); put("はがね", "steel"); put("フェアリー", "fairy");
    }};
    // --- ライフサイクルメソッド ---
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        updater = new AppUpdater(this);
        findViewById(R.id.checkUpdateButton).setOnClickListener(view -> updater.check(true));
        View screen = findViewById(R.id.mainScreen);
        int padding = screen.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(screen, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding + insets.left, padding + insets.top,
                    padding + insets.right, padding + insets.bottom);
            return windowInsets;
        });

        initializeViews(); // UI初期化
        addTypeIconsToGrid(); // タイプアイコン表示

        catalog = PokemonCatalog.get(this);
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        Set<String> savedGames = preferences.getStringSet(SELECTED_GAMES, null);
        if (savedGames == null) {
            savedGames = Collections.singleton(preferences.getString(LEGACY_SELECTED_GAME, null));
        }
        setGames(catalog.gamesForIds(savedGames));
        if (catalog.pokemonIn(Collections.emptySet()).isEmpty()) {
            pokemonSearchButton.setEnabled(false);
            gameFilterButton.setEnabled(false);
            Toast.makeText(this, R.string.pokedex_load_error, Toast.LENGTH_LONG).show();
        }
        if (savedInstanceState != null) {
            List<String> restoredTypes = savedInstanceState.getStringArrayList(SELECTED_TYPES);
            if (restoredTypes != null) selectedTypes.addAll(restoredTypes);
        }
        updateSearchButton();
        addTextWatcherToAutoComplete();
        setupClickListeners();
        updateSelectedTypesDisplay();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updater.onResume();
    }

    @Override
    protected void onPause() {
        updater.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        updater.onDestroy();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList(SELECTED_TYPES, new ArrayList<>(selectedTypes));
    }

    // --- 初期化メソッド ---
    // UI初期化
    private void initializeViews() {
        selectedType1Container = findViewById(R.id.selectedType1Container);
        selectedType1Image = findViewById(R.id.selectedType1Image);
        clearType1Button = findViewById(R.id.clearType1Button);
        selectedType2Container = findViewById(R.id.selectedType2Container);
        selectedType2Image = findViewById(R.id.selectedType2Image);
        clearType2Button = findViewById(R.id.clearType2Button);
        typeGrid = findViewById(R.id.typeGrid);
        searchButton = findViewById(R.id.searchButton);
        pokemonSearchAutoCompleteTextView = findViewById(R.id.pokemonSearchAutoCompleteTextView);
        pokemonSearchButton = findViewById(R.id.pokemonSearchButton);
        gameFilterButton = findViewById(R.id.gameFilterButton);
    }

    // タイプアイコンをグリッドに追加
    private void addTypeIconsToGrid() {
        float density = getResources().getDisplayMetrics().density;
        int iconSizePx = (int) (80 * density);
        int marginPx = (int) (4 * density);

        for (String type : allPokemonTypes) {
            ImageView imageView = new ImageView(this);
            String fileName = typeFileNameMap.get(type);
            int imageResId = getResources().getIdentifier("type_" + fileName, "drawable", getPackageName());

            if (imageResId != 0) {
                imageView.setImageResource(imageResId);
            }

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = iconSizePx;
            params.height = iconSizePx;
            params.setMargins(marginPx, marginPx, marginPx, marginPx);
            imageView.setLayoutParams(params);

            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setContentDescription(type);
            imageView.setTag(type);
            imageView.setOnClickListener(v -> onTypeIconClicked((String) v.getTag()));

            typeGrid.addView(imageView);
        }
    }

    // クリックリスナー設定
    private void setupClickListeners() {
        clearType1Button.setOnClickListener(v -> removeSelectedType(0));
        clearType2Button.setOnClickListener(v -> removeSelectedType(1));
        searchButton.setOnClickListener(v -> { // 相性検索ボタン
            if (!selectedTypes.isEmpty()) {
                Intent intent = new Intent(MainActivity.this, ResultActivity.class);
                intent.putExtra("TYPE1", selectedTypes.get(0));
                if (selectedTypes.size() > 1) {
                    intent.putExtra("TYPE2", selectedTypes.get(1));
                }
                intent.putStringArrayListExtra(PokemonCatalog.GAMES_EXTRA,
                        PokemonCatalog.idsForGames(selectedGames));
                startActivity(intent);
            } else {
                Toast.makeText(this, "タイプを選択してください", Toast.LENGTH_SHORT).show();
            }
        });

        gameFilterButton.setOnClickListener(v -> showGameFilter());
        pokemonSearchButton.setOnClickListener(v -> searchPokemon());

        // AutoCompleteTextViewの検索アクション（キーボードの検索ボタン）リスナー
        pokemonSearchAutoCompleteTextView.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchPokemon();
                return true; // イベントを消費したことを示す
            }
            return false;
        });

        // 候補を選んでから検索ボタンでタイプを設定する。
        pokemonSearchAutoCompleteTextView.setOnItemClickListener((parent, view, position, id) -> {
            // ボックスの中身は自動で更新される
            hideKeyboard(); // キーボードを隠す
        });
    }

    // AutoCompleteTextViewにTextWatcherを設定
    private void addTextWatcherToAutoComplete() {
        pokemonSearchAutoCompleteTextView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSearchButton();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });
    }

    private void updateSearchButton() {
        boolean empty = pokemonSearchAutoCompleteTextView.getText().toString().trim().isEmpty();
        pokemonSearchButton.setText(empty ? R.string.pokemon_browse : R.string.pokemon_search);
    }

    private void showGameFilter() {
        hideKeyboard();
        pokemonSearchAutoCompleteTextView.dismissDropDown();
        GameFilterDialog.show(this, getString(R.string.game_filter_title), catalog.games(),
                selectedGames, this::selectGames);
    }

    private void selectGames(Set<Game> games) {
        Set<String> ids = new HashSet<>(PokemonCatalog.idsForGames(games));
        setGames(catalog.gamesForIds(ids));
        getPreferences(MODE_PRIVATE).edit().putStringSet(SELECTED_GAMES, ids).apply();
    }

    private void setGames(Set<Game> games) {
        selectedGames = games;
        filteredPokemon = catalog.pokemonIn(games);
        gameFilterButton.setText(getString(R.string.selected_game_filter,
                GameFilterDialog.label(this, games), filteredPokemon.size()));
        pokemonSearchAutoCompleteTextView.setAdapter(new PokemonNameAdapter(this, filteredPokemon));
    }

    // --- アクションメソッド ---
    // タイプアイコンクリック処理
    private void onTypeIconClicked(String type) {
        if (selectedTypes.contains(type)) {
            selectedTypes.remove(type);
        } else {
            if (selectedTypes.size() < 2) {
                selectedTypes.add(type);
            } else {
                Toast.makeText(this, "タイプは2つまで選択できます", Toast.LENGTH_SHORT).show();
            }
        }
        updateSelectedTypesDisplay();
    }

    // 選択タイプ解除処理
    private void removeSelectedType(int index) {
        if (selectedTypes.size() > index) {
            selectedTypes.remove(index);
            updateSelectedTypesDisplay();
        }
    }

    // ポケモン検索処理
    private void searchPokemon() {
        String input = pokemonSearchAutoCompleteTextView.getText().toString();
        String query = PokemonCatalog.normalize(input);
        hideKeyboard();
        pokemonSearchAutoCompleteTextView.dismissDropDown();
        List<Pokemon> matches = matchingPokemon(query);
        if (query.isEmpty()) {
            showPokemonList(matches, query);
            return;
        }

        for (Pokemon pokemon : matches) {
            if (pokemon.isNamed(query)) {
                selectPokemon(pokemon);
                return;
            }
        }

        if (matches.size() == 1) {
            selectPokemon(matches.get(0));
        } else if (matches.isEmpty()) {
            Toast.makeText(this, getString(R.string.pokemon_not_found, input.trim()), Toast.LENGTH_SHORT).show();
        } else {
            showPokemonList(matches, query);
        }
    }

    private List<Pokemon> matchingPokemon(String query) {
        if (query.isEmpty()) return filteredPokemon;
        int number = PokemonCatalog.nationalNumber(query);
        List<Pokemon> matches = new ArrayList<>();
        for (Pokemon pokemon : filteredPokemon) {
            if (pokemon.matches(query, number)) matches.add(pokemon);
        }
        return matches;
    }

    private void showPokemonList(List<Pokemon> pokemon, String query) {
        if (pokemon.isEmpty()) {
            Toast.makeText(this, R.string.no_matching_pokemon, Toast.LENGTH_SHORT).show();
            return;
        }
        ListView list = new ListView(this);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(GameFilterDialog.label(this, selectedGames))
                .setView(list)
                .create();
        list.setAdapter(new PokemonListAdapter(this, pokemon, selectedGames, games -> {
            if (games.equals(selectedGames)) return;
            dialog.dismiss();
            selectGames(games);
            showPokemonList(matchingPokemon(query), query);
        }));
        list.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            selectPokemon(pokemon.get(position));
        });
        dialog.show();
    }

    private void selectPokemon(Pokemon pokemon) {
        pokemonSearchAutoCompleteTextView.setText(pokemon.name, false);
        selectedTypes.clear();
        selectedTypes.add(pokemon.type1);
        if (pokemon.type2 != null) selectedTypes.add(pokemon.type2);
        updateSelectedTypesDisplay();
        Toast.makeText(this, getString(R.string.pokemon_types_set, pokemon.name), Toast.LENGTH_SHORT).show();
    }

    // キーボードを隠す
    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
    }

    // --- UI更新メソッド ---
    // 選択タイプ表示更新
    private void updateSelectedTypesDisplay() {
        selectedType1Container.setVisibility(View.GONE);
        selectedType2Container.setVisibility(View.GONE);

        if (selectedTypes.size() > 0) {
            updateSelectedTypeView(selectedType1Container, selectedType1Image, selectedTypes.get(0));
        }
        if (selectedTypes.size() > 1) {
            updateSelectedTypeView(selectedType2Container, selectedType2Image, selectedTypes.get(1));
        }
    }

    // 選択タイプ表示更新の補助
    private void updateSelectedTypeView(FrameLayout container, ImageView imageView, String type) {
        String fileName = typeFileNameMap.get(type);
        int imageResId = getResources().getIdentifier("type_" + fileName, "drawable", getPackageName());
        if (imageResId != 0) {
            imageView.setImageResource(imageResId);
        }
        imageView.setContentDescription(type);
        container.setVisibility(View.VISIBLE);
    }

}
