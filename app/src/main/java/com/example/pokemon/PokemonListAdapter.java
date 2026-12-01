package com.example.pokemon;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.pokemon.PokemonCatalog.Game;
import com.example.pokemon.PokemonCatalog.Pokemon;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class PokemonListAdapter extends ArrayAdapter<Pokemon> {
    private final LayoutInflater inflater;
    private final Set<Game> selectedGames;
    private final Consumer<Set<Game>> onSelectGames;

    PokemonListAdapter(Context context, List<Pokemon> pokemon, Set<Game> selectedGames,
                       Consumer<Set<Game>> onSelectGames) {
        super(context, R.layout.list_item_pokedex, pokemon);
        inflater = LayoutInflater.from(context);
        this.selectedGames = selectedGames;
        this.onSelectGames = onSelectGames;
    }

    @NonNull
    @Override
    public View getView(int position, View recycled, @NonNull ViewGroup parent) {
        View row = recycled == null ? inflater.inflate(R.layout.list_item_pokedex, parent, false) : recycled;
        Pokemon pokemon = getItem(position);
        TextView name = row.findViewById(R.id.pokedexEntry);
        name.setText(getContext().getString(R.string.pokemon_list_entry, pokemon.number, pokemon.name));
        PokemonGameTag.bind(row, pokemon, selectedGames, onSelectGames);
        return row;
    }
}
