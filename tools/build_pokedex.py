"""Build the offline catalog from a pinned PokéAPI CSV snapshot."""

import argparse
from collections import defaultdict
import csv
import json
from pathlib import Path
from unicodedata import normalize
from urllib.request import urlopen


REVISION = "de6760be38b60a3024f1d9054330ff265f0dc619"
CSV_URL = f"https://raw.githubusercontent.com/PokeAPI/pokeapi/{REVISION}/data/v2/csv"
ASSET = Path(__file__).resolve().parents[1] / "app/src/main/assets/pokedex.json"

# Each entry uses PokéAPI version-group IDs and the game's regional Pokédex IDs.
# Expansion passes are covered by the same filter as their base game.
GAMES = (
    ("legends-za", "LEGENDS Z-A・M次元ラッシュ", (30, 31), (34, 35)),
    ("champions", "Pokémon Champions", (32,), (36,)),
    ("scarlet-violet", "スカーレット・バイオレット・ゼロの秘宝", (25, 26, 27), (31, 32, 33)),
    ("legends-arceus", "LEGENDS アルセウス", (24,), (30,)),
    ("brilliant-diamond-shining-pearl", "ブリリアントダイヤモンド・シャイニングパール", (23,), (5,)),
    ("sword-shield", "ソード・シールド・エキスパンションパス", (20, 21, 22), (27, 28, 29)),
    ("lets-go", "Let's Go! ピカチュウ・イーブイ", (19,), (26,)),
    ("ultra-sun-ultra-moon", "ウルトラサン・ウルトラムーン", (18,), (21,)),
    ("sun-moon", "サン・ムーン", (17,), (16,)),
    ("omega-ruby-alpha-sapphire", "オメガルビー・アルファサファイア", (16,), (15,)),
    ("x-y", "X・Y", (15,), (12, 13, 14)),
    ("black-2-white-2", "ブラック2・ホワイト2", (14,), (9,)),
    ("black-white", "ブラック・ホワイト", (11,), (8,)),
    ("heartgold-soulsilver", "ハートゴールド・ソウルシルバー", (10,), (7,)),
    ("platinum", "プラチナ", (9,), (6,)),
    ("diamond-pearl", "ダイヤモンド・パール", (8,), (5,)),
    ("firered-leafgreen", "ファイアレッド・リーフグリーン", (7,), (2,)),
    ("emerald", "エメラルド", (6,), (4,)),
    ("ruby-sapphire", "ルビー・サファイア", (5,), (4,)),
    ("crystal", "クリスタル", (4,), (3,)),
    ("gold-silver", "金・銀", (3,), (3,)),
    ("yellow", "ピカチュウ", (2,), (2,)),
    ("red-green-blue", "赤・緑・青", (1, 28, 29), (2,)),
)

JAPANESE_FORM_NAMES = {
    "tauros-paldea-combat-breed": "パルデアのすがた・コンバットしゅ",
    "tauros-paldea-blaze-breed": "パルデアのすがた・ブレイズしゅ",
    "tauros-paldea-aqua-breed": "パルデアのすがた・ウォーターしゅ",
    "darmanitan-galar-zen": "ガラルのすがた・ダルマモード",
    "meowstic-male-mega": "メガニャオニクス（オス）",
    "meowstic-female-mega": "メガニャオニクス（メス）",
    "zygarde-10-power-construct": "10%フォルム・スワームチェンジ",
    "minior-red-meteor": "りゅうせいのすがた・赤",
    "minior-orange-meteor": "りゅうせいのすがた・橙",
    "minior-yellow-meteor": "りゅうせいのすがた・黄",
    "minior-green-meteor": "りゅうせいのすがた・緑",
    "minior-blue-meteor": "りゅうせいのすがた・青",
    "minior-indigo-meteor": "りゅうせいのすがた・藍",
    "minior-violet-meteor": "りゅうせいのすがた・紫",
    "magearna-original-mega": "メガマギアナ（500ねんまえのいろ）",
    "tatsugiri-curly-mega": "メガシャリタツ（そったすがた）",
    "tatsugiri-droopy-mega": "メガシャリタツ（たれたすがた）",
    "tatsugiri-stretchy-mega": "メガシャリタツ（のびたすがた）",
    "raticate-totem-alola": "アローラのすがた・ぬし",
    "greninja-battle-bond": "きずなへんげ",
    "mimikyu-totem-disguised": "ばけたすがた・ぬし",
    "mimikyu-totem-busted": "ばれたすがた・ぬし",
    "marowak-totem": "アローラのすがた・ぬし",
    "pikachu-starter": "相棒",
    "eevee-starter": "相棒",
}


def read_csv(directory, name):
    path = directory / f"{name}.csv"
    if not path.exists():
        with urlopen(f"{CSV_URL}/{name}.csv", timeout=45) as response:
            path.write_bytes(response.read())
    with path.open(encoding="utf-8", newline="") as file:
        yield from csv.DictReader(file)


def build(directory):
    species = {row["id"]: row for row in read_csv(directory, "pokemon_species")}
    pokemon = list(read_csv(directory, "pokemon"))
    japanese = "11"
    species_names = {
        row["pokemon_species_id"]: row["name"]
        for row in read_csv(directory, "pokemon_species_names")
        if row["local_language_id"] == japanese
    }
    types = {
        row["type_id"]: row["name"]
        for row in read_csv(directory, "type_names")
        if row["local_language_id"] == japanese and 1 <= int(row["type_id"]) <= 18
    }
    pokemon_types = defaultdict(dict)
    for row in read_csv(directory, "pokemon_types"):
        pokemon_types[row["pokemon_id"]][row["slot"]] = types[row["type_id"]]

    forms = {}
    for row in read_csv(directory, "pokemon_forms"):
        if row["is_default"] == "1" or row["pokemon_id"] not in forms:
            forms[row["pokemon_id"]] = row
    form_names = {
        row["pokemon_form_id"]: row
        for row in read_csv(directory, "pokemon_form_names")
        if row["local_language_id"] == japanese
    }

    dex_species = defaultdict(set)
    for row in read_csv(directory, "pokemon_dex_numbers"):
        dex_species[int(row["pokedex_id"])].add(row["species_id"])
    moves_by_game = defaultdict(set)
    for row in read_csv(directory, "pokemon_moves"):
        moves_by_game[row["pokemon_id"]].add(int(row["version_group_id"]))

    roster = defaultdict(list)
    for row in pokemon:
        roster[row["species_id"]].append(row)

    pokemon_games = defaultdict(list)
    for key, _, versions, dex_ids in GAMES:
        version_set = set(versions)
        for species_id in set.union(*(dex_species[dex] for dex in dex_ids)):
            candidates = roster[species_id]
            in_game = [
                row for row in candidates
                if moves_by_game[row["id"]] & version_set
                or (
                    row["is_default"] == "0"
                    and not moves_by_game[row["id"]]
                    and int(forms[row["id"]]["introduced_in_version_group_id"]) in version_set
                )
            ]
            # A published Pokédex entry still counts when its learnset is missing.
            if not in_game:
                in_game = [row for row in candidates if row["is_default"] == "1"]
            for row in in_game:
                pokemon_games[row["id"]].append(key)

    records = []
    names_seen = set()
    for row in sorted(pokemon, key=lambda row: (int(row["species_id"]), -int(row["is_default"]), int(row["id"]))):
        pokemon_id = row["id"]
        species_id = row["species_id"]
        default = row["is_default"] == "1"
        base_name = species_names[species_id]
        name = base_name
        if not default:
            info = form_names.get(forms[pokemon_id]["id"], {})
            form_name = JAPANESE_FORM_NAMES.get(row["identifier"]) or info.get("pokemon_name") or info.get("form_name")
            if not form_name and "-totem" in row["identifier"]:
                form_name = "ぬし"
            if not form_name:
                raise ValueError(f"Missing Japanese form name: {row['identifier']}")
            form_name = normalize("NFKC", form_name)
            name = form_name if base_name in form_name else f"{base_name}（{form_name}）"

        search_name = normalize("NFKC", name)
        if search_name in names_seen:
            raise ValueError(f"Duplicate Pokémon name: {name} ({row['identifier']})")
        names_seen.add(search_name)
        type_slots = pokemon_types[pokemon_id]
        records.append({
            "図鑑番号": int(species_id),
            "名前": name,
            "タイプ1": type_slots["1"],
            "タイプ2": type_slots.get("2"),
            "種類": int(species[species_id]["evolution_chain_id"]),
            "作品": pokemon_games[pokemon_id],
        })

    assert {record["図鑑番号"] for record in records} == {int(number) for number in dex_species[1]}
    for key, _, _, dex_ids in GAMES:
        expected = {int(number) for dex in dex_ids for number in dex_species[dex]}
        actual = {record["図鑑番号"] for record in records if key in record["作品"]}
        assert actual == expected, (key, actual ^ expected)

    return {
        "source": f"https://github.com/PokeAPI/pokeapi/tree/{REVISION}/data/v2/csv",
        "games": [{"id": key, "name": name} for key, name, _, _ in GAMES],
        "pokemon": records,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True, help="Directory for source CSV files")
    parser.add_argument("--output", type=Path, default=ASSET)
    args = parser.parse_args()
    args.cache.mkdir(parents=True, exist_ok=True)
    catalog = build(args.cache)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8", newline="\n") as file:
        file.write(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"{len(catalog['pokemon'])} rows, {len(catalog['games'])} filters: {args.output}")


if __name__ == "__main__":
    main()
