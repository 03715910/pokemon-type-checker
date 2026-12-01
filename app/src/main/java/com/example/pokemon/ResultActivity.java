package com.example.pokemon;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.pokemon.PokemonCatalog.Game;
import com.example.pokemon.PokemonCatalog.Pokemon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ResultActivity extends AppCompatActivity {

    private final Map<String, Map<String, Double>> typeChart = new HashMap<>();
    private String defenseType1, defenseType2;
    private ImageView defenseType1ImageView, defenseType2ImageView;
    private LinearLayout resultsContainer, attackListHeader;
    private ImageView expandIcon;
    private final Map<String, String> typeFileNameMap = new HashMap<String, String>() {{
        put("ノーマル", "normal"); put("ほのお", "fire"); put("みず", "water");
        put("でんき", "electric"); put("くさ", "grass"); put("こおり", "ice");
        put("かくとう", "fighting"); put("どく", "poison"); put("じめん", "ground");
        put("ひこう", "flying"); put("エスパー", "psychic"); put("むし", "bug");
        put("いわ", "rock"); put("ゴースト", "ghost"); put("ドラゴン", "dragon");
        put("あく", "dark"); put("はがね", "steel"); put("フェアリー", "fairy");
    }};

    private LinearLayout pokemonListHeader, pokemonContainer;
    private ImageView pokemonExpandIcon;

    private PokemonCatalog catalog;
    private Set<Game> selectedGames;

    private static class TypeResult {
        final String attackType;
        final double effectiveness;
        public TypeResult(String type, double eff) { this.attackType = type; this.effectiveness = eff; }
        public String getAttackType() { return attackType; }
        public double getEffectiveness() { return effectiveness; }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);
        initializeViews();
        Intent intent = getIntent();
        defenseType1 = intent.getStringExtra("TYPE1");
        defenseType2 = intent.getStringExtra("TYPE2");
        setupTypeChart();
        displayDefenseTypes();
        calculateAndDisplayResults();
        catalog = PokemonCatalog.get(this);
        List<String> gameIds = intent.getStringArrayListExtra(PokemonCatalog.GAMES_EXTRA);
        if (gameIds == null) {
            gameIds = Collections.singletonList(intent.getStringExtra(PokemonCatalog.GAME_EXTRA));
        }
        selectedGames = catalog.gamesForIds(gameIds);
        TextView gameName = findViewById(R.id.resultGameName);
        gameName.setText(GameFilterDialog.label(this, selectedGames));
        setupClickListeners();
    }

    private void initializeViews() {
        defenseType1ImageView = findViewById(R.id.defenseType1ImageView);
        defenseType2ImageView = findViewById(R.id.defenseType2ImageView);
        attackListHeader = findViewById(R.id.attackListHeader);
        resultsContainer = findViewById(R.id.resultsContainer);
        expandIcon = findViewById(R.id.expandIcon);
        pokemonListHeader = findViewById(R.id.pokemonListHeader);
        pokemonContainer = findViewById(R.id.pokemonContainer);
        pokemonExpandIcon = findViewById(R.id.pokemonExpandIcon);
    }

    private void setupClickListeners() {
        attackListHeader.setOnClickListener(v -> toggleVisibility(resultsContainer, expandIcon));
        pokemonListHeader.setOnClickListener(v -> {
            if (pokemonContainer.getChildCount() == 0) displaySuperEffectivePokemon();
            toggleVisibility(pokemonContainer, pokemonExpandIcon);
        });
    }

    private void toggleVisibility(View content, ImageView icon) {
        if (content.getVisibility() == View.GONE) {
            content.setVisibility(View.VISIBLE);
            icon.setImageResource(android.R.drawable.arrow_up_float);
        } else {
            content.setVisibility(View.GONE);
            icon.setImageResource(android.R.drawable.arrow_down_float);
        }
    }

    private void displaySuperEffectivePokemon() {
        if (defenseType1 == null) return;

        List<String> superEffectiveTypes = new ArrayList<>();
        for (String attackType : typeChart.keySet()) {
            double eff1 = typeChart.get(attackType).get(defenseType1);
            double eff2 = defenseType2 == null ? 1.0 : typeChart.get(attackType).get(defenseType2);
            if (eff1 * eff2 >= 2.0) {
                superEffectiveTypes.add(attackType);
            }
        }

        Map<Integer, List<Pokemon>> groups = new LinkedHashMap<>();
        for (Pokemon pokemon : catalog.pokemonIn(selectedGames)) {
            if (superEffectiveTypes.contains(pokemon.type1) || superEffectiveTypes.contains(pokemon.type2)) {
                groups.computeIfAbsent(pokemon.evolutionChain, key -> new ArrayList<>()).add(pokemon);
            }
        }

        if (groups.isEmpty()) {
            TextView emptyView = new TextView(this);
            emptyView.setText(catalog.pokemonIn(Collections.emptySet()).isEmpty()
                    ? R.string.pokedex_load_error : R.string.no_matching_pokemon);
            emptyView.setPadding(16, 16, 16, 16);
            pokemonContainer.addView(emptyView);
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (List<Pokemon> evolutionLine : groups.values()) {
            if (evolutionLine.size() == 1) {
                addPokemonRow(inflater, pokemonContainer, evolutionLine.get(0));
                continue;
            }

            View header = inflater.inflate(R.layout.list_header_evolution, pokemonContainer, false);
            TextView headerText = header.findViewById(R.id.evolutionNameTextView);
            ImageView headerIcon = header.findViewById(R.id.evolutionExpandIcon);
            headerText.setText(evolutionLine.get(0).name);

            LinearLayout evolutionContainer = new LinearLayout(this);
            evolutionContainer.setOrientation(LinearLayout.VERTICAL);
            evolutionContainer.setVisibility(View.GONE);
            header.setOnClickListener(v -> {
                if (evolutionContainer.getChildCount() == 0) {
                    for (Pokemon pokemon : evolutionLine) {
                        addPokemonRow(inflater, evolutionContainer, pokemon);
                    }
                }
                toggleVisibility(evolutionContainer, headerIcon);
            });
            pokemonContainer.addView(header);
            pokemonContainer.addView(evolutionContainer);
        }
    }

    private void addPokemonRow(LayoutInflater inflater, LinearLayout container, Pokemon pokemon) {
        View row = inflater.inflate(R.layout.list_item_pokemon, container, false);
        TextView name = row.findViewById(R.id.pokemonNameTextView);
        LinearLayout types = row.findViewById(R.id.pokemonTypesContainer);
        name.setText(pokemon.name);
        PokemonGameTag.bind(row, pokemon, selectedGames, null);
        addTypeIconToView(types, pokemon.type1);
        addTypeIconToView(types, pokemon.type2);
        container.addView(row);
    }

    private void addTypeIconToView(LinearLayout container, String typeName) {
        if (typeName == null || typeName.isEmpty()) return;
        ImageView typeIcon = new ImageView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(80, 80);
        params.setMarginStart(8);
        typeIcon.setLayoutParams(params);
        String fileName = typeFileNameMap.get(typeName);
        int resId = getResources().getIdentifier("type_" + fileName, "drawable", getPackageName());
        if (resId != 0) {
            typeIcon.setImageResource(resId);
            container.addView(typeIcon);
        }
    }

    private void displayDefenseTypes() {
        if (defenseType1 != null) {
            String fileName1 = typeFileNameMap.get(defenseType1);
            int imageResId1 = getResources().getIdentifier("type_" + fileName1, "drawable", getPackageName());
            if (imageResId1 != 0) defenseType1ImageView.setImageResource(imageResId1);
        }
        if (defenseType2 != null) {
            String fileName2 = typeFileNameMap.get(defenseType2);
            int imageResId2 = getResources().getIdentifier("type_" + fileName2, "drawable", getPackageName());
            if (imageResId2 != 0) defenseType2ImageView.setImageResource(imageResId2);
            defenseType2ImageView.setVisibility(View.VISIBLE);
        } else {
            defenseType2ImageView.setVisibility(View.GONE);
        }
    }

    private void calculateAndDisplayResults() {
        if (defenseType1 == null) return;
        List<String> attackTypes = Arrays.asList(
                "ノーマル", "ほのお", "みず", "でんき", "くさ", "こおり", "かくとう", "どく",
                "じめん", "ひこう", "エスパー", "むし", "いわ", "ゴースト", "ドラゴン", "あく",
                "はがね", "フェアリー"
        );
        List<TypeResult> resultsList = new ArrayList<>();
        for (String attackType : attackTypes) {
            double effectiveness1 = typeChart.get(attackType).get(defenseType1);
            double effectiveness2 = (defenseType2 != null) ? typeChart.get(attackType).get(defenseType2) : 1.0;
            double finalEffectiveness = effectiveness1 * effectiveness2;
            resultsList.add(new TypeResult(attackType, finalEffectiveness));
        }
        Collections.sort(resultsList, (o1, o2) -> Double.compare(o2.getEffectiveness(), o1.getEffectiveness()));
        LayoutInflater inflater = LayoutInflater.from(this);
        resultsContainer.removeAllViews();
        for (TypeResult result : resultsList) {
            String attackType = result.getAttackType();
            double finalEffectiveness = result.getEffectiveness();
            View resultRow = inflater.inflate(R.layout.list_item_result, resultsContainer, false);
            ImageView attackTypeImageView = resultRow.findViewById(R.id.attackTypeImageView);
            TextView attackTypeNameTextView = resultRow.findViewById(R.id.attackTypeNameTextView);
            TextView effectivenessTextView = resultRow.findViewById(R.id.effectivenessTextView);
            String attackFileName = typeFileNameMap.get(attackType);
            int attackImageResId = getResources().getIdentifier("type_" + attackFileName, "drawable", getPackageName());
            if (attackImageResId != 0) attackTypeImageView.setImageResource(attackImageResId);
            attackTypeNameTextView.setText(attackType);
            effectivenessTextView.setText("x " + finalEffectiveness);
            if (finalEffectiveness > 1.0) {
                effectivenessTextView.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
            } else if (finalEffectiveness < 1.0 && finalEffectiveness > 0) {
                effectivenessTextView.setTextColor(ContextCompat.getColor(this, android.R.color.holo_blue_dark));
            } else if (finalEffectiveness == 0) {
                effectivenessTextView.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray));
            } else {
                effectivenessTextView.setTextColor(ContextCompat.getColor(this, android.R.color.black));
            }
            resultsContainer.addView(resultRow);
        }
    }

    private void setupTypeChart() {
        typeChart.put("ノーマル", new HashMap<String, Double>() {{ put("いわ", 0.5); put("ゴースト", 0.0); put("はがね", 0.5); }});
        typeChart.put("ほのお", new HashMap<String, Double>() {{ put("くさ", 2.0); put("こおり", 2.0); put("むし", 2.0); put("はがね", 2.0); put("ほのお", 0.5); put("みず", 0.5); put("いわ", 0.5); put("ドラゴン", 0.5); }});
        typeChart.put("みず", new HashMap<String, Double>() {{ put("ほのお", 2.0); put("じめん", 2.0); put("いわ", 2.0); put("みず", 0.5); put("くさ", 0.5); put("ドラゴン", 0.5); }});
        typeChart.put("でんき", new HashMap<String, Double>() {{ put("みず", 2.0); put("ひこう", 2.0); put("でんき", 0.5); put("くさ", 0.5); put("ドラゴン", 0.5); put("じめん", 0.0); }});
        typeChart.put("くさ", new HashMap<String, Double>() {{ put("みず", 2.0); put("じめん", 2.0); put("いわ", 2.0); put("ほのお", 0.5); put("くさ", 0.5); put("どく", 0.5); put("ひこう", 0.5); put("むし", 0.5); put("ドラゴン", 0.5); put("はがね", 0.5); }});
        typeChart.put("こおり", new HashMap<String, Double>() {{ put("くさ", 2.0); put("じめん", 2.0); put("ひこう", 2.0); put("ドラゴン", 2.0); put("ほのお", 0.5); put("みず", 0.5); put("こおり", 0.5); put("はがね", 0.5); }});
        typeChart.put("かくとう", new HashMap<String, Double>() {{ put("ノーマル", 2.0); put("こおり", 2.0); put("いわ", 2.0); put("あく", 2.0); put("はがね", 2.0); put("どく", 0.5); put("ひこう", 0.5); put("エスパー", 0.5); put("むし", 0.5); put("フェアリー", 0.5); put("ゴースト", 0.0); }});
        typeChart.put("どく", new HashMap<String, Double>() {{ put("くさ", 2.0); put("フェアリー", 2.0); put("どく", 0.5); put("じめん", 0.5); put("いわ", 0.5); put("ゴースト", 0.5); put("はがね", 0.0); }});
        typeChart.put("じめん", new HashMap<String, Double>() {{ put("ほのお", 2.0); put("でんき", 2.0); put("どく", 2.0); put("いわ", 2.0); put("はがね", 2.0); put("くさ", 0.5); put("むし", 0.5); put("ひこう", 0.0); }});
        typeChart.put("ひこう", new HashMap<String, Double>() {{ put("くさ", 2.0); put("かくとう", 2.0); put("むし", 2.0); put("でんき", 0.5); put("いわ", 0.5); put("はがね", 0.5); }});
        typeChart.put("エスパー", new HashMap<String, Double>() {{ put("かくとう", 2.0); put("どく", 2.0); put("エスパー", 0.5); put("はがね", 0.5); put("あく", 0.0); }});
        typeChart.put("むし", new HashMap<String, Double>() {{ put("くさ", 2.0); put("エスパー", 2.0); put("あく", 2.0); put("ほのお", 0.5); put("かくとう", 0.5); put("どく", 0.5); put("ひこう", 0.5); put("ゴースト", 0.5); put("はがね", 0.5); put("フェアリー", 0.5); }});
        typeChart.put("いわ", new HashMap<String, Double>() {{ put("ほのお", 2.0); put("こおり", 2.0); put("ひこう", 2.0); put("むし", 2.0); put("かくとう", 0.5); put("じめん", 0.5); put("はがね", 0.5); }});
        typeChart.put("ゴースト", new HashMap<String, Double>() {{ put("エスパー", 2.0); put("ゴースト", 2.0); put("あく", 0.5); put("ノーマル", 0.0); }});
        typeChart.put("ドラゴン", new HashMap<String, Double>() {{ put("ドラゴン", 2.0); put("はがね", 0.5); put("フェアリー", 0.0); }});
        typeChart.put("あく", new HashMap<String, Double>() {{ put("エスパー", 2.0); put("ゴースト", 2.0); put("かくとう", 0.5); put("あく", 0.5); put("フェアリー", 0.5); }});
        typeChart.put("はがね", new HashMap<String, Double>() {{ put("こおり", 2.0); put("いわ", 2.0); put("フェアリー", 2.0); put("ほのお", 0.5); put("みず", 0.5); put("でんき", 0.5); put("はがね", 0.5); }});
        typeChart.put("フェアリー", new HashMap<String, Double>() {{ put("かくとう", 2.0); put("ドラゴン", 2.0); put("あく", 2.0); put("ほのお", 0.5); put("どく", 0.5); put("はがね", 0.5); }});

        List<String> allTypes = Arrays.asList("ノーマル", "ほのお", "みず", "でんき", "くさ", "こおり", "かくとう", "どく", "じめん", "ひこう", "エスパー", "むし", "いわ", "ゴースト", "ドラゴン", "あく", "はがね", "フェアリー");
        for (String attackType : typeChart.keySet()) {
            Map<String, Double> effectivenessMap = typeChart.get(attackType);
            for (String defenseType : allTypes) {
                if (!effectivenessMap.containsKey(defenseType)) {
                    effectivenessMap.put(defenseType, 1.0);
                }
            }
        }
    }
}
