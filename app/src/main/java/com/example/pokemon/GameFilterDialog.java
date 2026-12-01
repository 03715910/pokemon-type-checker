package com.example.pokemon;

import android.content.Context;
import android.content.DialogInterface;

import androidx.appcompat.app.AlertDialog;

import com.example.pokemon.PokemonCatalog.Game;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class GameFilterDialog {
    private GameFilterDialog() {}

    static void show(Context context, String title, List<Game> choices,
                     Set<Game> selectedGames, Consumer<Set<Game>> onApply) {
        Set<Game> draft = new LinkedHashSet<>(selectedGames);
        String[] labels = new String[choices.size()];
        boolean[] checks = new boolean[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            Game game = choices.get(i);
            labels[i] = game.name;
            checks[i] = draft.contains(game);
        }

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setMultiChoiceItems(labels, checks, (picker, position, checked) -> {
                    Game game = choices.get(position);
                    if (checked) draft.add(game);
                    else draft.remove(game);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.clear_game_filter, null)
                .setPositiveButton(R.string.apply_game_filter, (picker, position) -> onApply.accept(draft))
                .show();
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(view -> {
            draft.clear();
            for (int i = 0; i < checks.length; i++) {
                checks[i] = false;
                dialog.getListView().setItemChecked(i, false);
            }
        });
    }

    static String label(Context context, Set<Game> games) {
        if (games.isEmpty()) return context.getString(R.string.all_games);
        String firstGame = games.iterator().next().name;
        return games.size() == 1 ? firstGame
                : context.getString(R.string.pokemon_game_tag_more, firstGame, games.size() - 1);
    }
}
