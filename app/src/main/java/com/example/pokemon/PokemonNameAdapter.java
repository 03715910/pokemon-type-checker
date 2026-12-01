package com.example.pokemon;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.Filter;

import com.example.pokemon.PokemonCatalog.Pokemon;

import java.util.ArrayList;
import java.util.List;

final class PokemonNameAdapter extends ArrayAdapter<String> {
    private final Filter nameFilter;

    PokemonNameAdapter(Context context, List<Pokemon> roster) {
        super(context, android.R.layout.simple_dropdown_item_1line, new ArrayList<>());
        nameFilter = new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence constraint) {
                String query = constraint == null ? "" : PokemonCatalog.normalize(constraint.toString());
                int number = PokemonCatalog.nationalNumber(query);
                List<String> names = new ArrayList<>();
                if (!query.isEmpty()) {
                    for (Pokemon pokemon : roster) {
                        if (pokemon.matches(query, number)) names.add(pokemon.name);
                    }
                }
                FilterResults results = new FilterResults();
                results.count = names.size();
                results.values = names;
                return results;
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void publishResults(CharSequence constraint, FilterResults results) {
                setNotifyOnChange(false);
                clear();
                addAll((List<String>) results.values);
                notifyDataSetChanged();
            }
        };
    }

    @Override
    public Filter getFilter() {
        return nameFilter;
    }
}
