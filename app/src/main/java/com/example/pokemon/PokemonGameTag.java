package com.example.pokemon;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.pokemon.PokemonCatalog.Game;
import com.example.pokemon.PokemonCatalog.Pokemon;

import java.util.function.Consumer;

final class PokemonGameTag {
    private PokemonGameTag() {}

    static void bind(View row, Pokemon pokemon, Game selectedGame, @Nullable Consumer<Game> onSelectGame) {
        TextView tag = row.findViewById(R.id.pokemonGameTag);
        Context context = row.getContext();
        if (pokemon.games.isEmpty()) {
            tag.setText(R.string.pokemon_games_unlisted);
            tag.setOnClickListener(null);
            tag.setClickable(false);
            return;
        }

        Game shownGame = pokemon.games.contains(selectedGame) ? selectedGame : pokemon.games.get(0);
        int otherGames = pokemon.games.size() - 1;
        tag.setText(otherGames == 0 ? shownGame.name
                : context.getString(R.string.pokemon_game_tag_more, shownGame.name, otherGames));
        tag.setOnClickListener(view -> showGames(context, pokemon, selectedGame, onSelectGame));
    }

    private static void showGames(Context context, Pokemon pokemon, Game selectedGame,
                                  @Nullable Consumer<Game> onSelectGame) {
        String[] names = new String[pokemon.games.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = pokemon.games.get(i).name;
        }
        String entry = context.getString(R.string.pokemon_list_entry, pokemon.number, pokemon.name);
        AlertDialog.Builder dialog = new AlertDialog.Builder(context)
                .setTitle(context.getString(R.string.pokemon_game_tags_title, entry))
                .setNegativeButton(R.string.close, null);
        if (onSelectGame == null) {
            dialog.setItems(names, null);
        } else {
            dialog.setSingleChoiceItems(names, pokemon.games.indexOf(selectedGame), (picker, index) -> {
                picker.dismiss();
                onSelectGame.accept(pokemon.games.get(index));
            });
        }
        dialog.show();
    }
}
