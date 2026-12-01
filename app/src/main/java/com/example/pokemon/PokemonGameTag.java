package com.example.pokemon;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.pokemon.PokemonCatalog.Game;
import com.example.pokemon.PokemonCatalog.Pokemon;

import java.util.Set;
import java.util.function.Consumer;

final class PokemonGameTag {
    private PokemonGameTag() {}

    static void bind(View row, Pokemon pokemon, Set<Game> selectedGames,
                     @Nullable Consumer<Set<Game>> onSelectGames) {
        TextView tag = row.findViewById(R.id.pokemonGameTag);
        Context context = row.getContext();
        if (pokemon.games.isEmpty()) {
            tag.setText(R.string.pokemon_games_unlisted);
            tag.setOnClickListener(null);
            tag.setClickable(false);
            return;
        }

        Game shownGame = pokemon.games.stream().filter(selectedGames::contains)
                .findFirst().orElse(pokemon.games.get(0));
        int otherGames = pokemon.games.size() - 1;
        tag.setText(otherGames == 0 ? shownGame.name
                : context.getString(R.string.pokemon_game_tag_more, shownGame.name, otherGames));
        tag.setOnClickListener(view -> showGames(context, pokemon, selectedGames, onSelectGames));
    }

    private static void showGames(Context context, Pokemon pokemon, Set<Game> selectedGames,
                                  @Nullable Consumer<Set<Game>> onSelectGames) {
        String entry = context.getString(R.string.pokemon_list_entry, pokemon.number, pokemon.name);
        String title = context.getString(R.string.pokemon_game_tags_title, entry);
        if (onSelectGames != null) {
            GameFilterDialog.show(context, title, pokemon.games, selectedGames, onSelectGames);
            return;
        }

        String[] names = new String[pokemon.games.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = pokemon.games.get(i).name;
        }
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setItems(names, null)
                .setNegativeButton(R.string.close, null)
                .show();
    }
}
