"""Build the offline catalog from PokéAPI CSVs or the editable 全国図鑑 sheet."""

import argparse
from collections import defaultdict
from contextlib import closing
import csv
import json
from pathlib import Path
from tempfile import NamedTemporaryFile
from unicodedata import normalize
from urllib.request import urlopen


REVISION = "de6760be38b60a3024f1d9054330ff265f0dc619"
CSV_URL = f"https://raw.githubusercontent.com/PokeAPI/pokeapi/{REVISION}/data/v2/csv"
SOURCE = f"https://github.com/PokeAPI/pokeapi/tree/{REVISION}/data/v2/csv"
ASSET = Path(__file__).resolve().parents[1] / "app/src/main/assets/pokedex.json"
WORKBOOK_COLUMNS = ("図鑑番号", "名前", "タイプ1", "タイプ2", "種類", "掲載作品")
TYPE_NAMES = frozenset((
    "ノーマル", "ほのお", "みず", "でんき", "くさ", "こおり", "かくとう", "どく", "じめん",
    "ひこう", "エスパー", "むし", "いわ", "ゴースト", "ドラゴン", "あく", "はがね", "フェアリー",
))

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

    return catalog_with(records)


def catalog_with(records):
    return {
        "source": SOURCE,
        "games": [{"id": key, "name": name} for key, name, _, _ in GAMES],
        "pokemon": records,
    }


def build_from_workbook(path):
    try:
        from openpyxl import load_workbook
    except ImportError as exc:
        raise ValueError("Excel import requires openpyxl. Install it with: python -m pip install openpyxl") from exc

    game_ids = {name: key for key, name, _, _ in GAMES}
    records = []
    names_seen = set()
    with closing(load_workbook(path, read_only=True, data_only=True)) as workbook:
        if "全国図鑑" not in workbook.sheetnames:
            raise ValueError("全国図鑑シートが見つかりません。")
        rows = iter(workbook["全国図鑑"].values)
        header = next(rows, ())
        if any(header.count(column) != 1 for column in WORKBOOK_COLUMNS):
            raise ValueError("全国図鑑シートの見出しを確認してください。 " + "、".join(WORKBOOK_COLUMNS))
        positions = [header.index(column) for column in WORKBOOK_COLUMNS]

        for line, row in enumerate(rows, start=2):
            values = [row[index] if index < len(row) else None for index in positions]
            if all(value is None or value == "" for value in values):
                continue
            number, name, type1, type2, evolution, games = [
                value.strip() if isinstance(value, str) else value for value in values
            ]
            location = f"全国図鑑 {line}行目"
            if type(number) is not int or not 1 <= number <= 9999:
                raise ValueError(f"{location}の図鑑番号は1〜9999の整数を入力してください。")
            if not isinstance(name, str) or not name:
                raise ValueError(f"{location}の名前を入力してください。")
            search_name = normalize("NFKC", name).casefold()
            if search_name in names_seen:
                raise ValueError(f"{location}の名前「{name}」が重複しています。")
            names_seen.add(search_name)
            if type1 not in TYPE_NAMES or (type2 not in (None, "") and type2 not in TYPE_NAMES):
                raise ValueError(f"{location}のタイプを確認してください。")
            if type(evolution) is not int or evolution < 1:
                raise ValueError(f"{location}の種類には正の整数を入力してください。")
            if games is not None and not isinstance(games, str):
                raise ValueError(f"{location}の掲載作品を文字列で入力してください。")

            titles = dict.fromkeys(part.strip() for part in (games or "").split("/") if part.strip())
            unknown = [title for title in titles if title not in game_ids]
            if unknown:
                raise ValueError(f"{location}に未登録の作品タグがあります。 " + "、".join(unknown))
            records.append({
                "図鑑番号": number,
                "名前": name,
                "タイプ1": type1,
                "タイプ2": type2 or None,
                "種類": evolution,
                "作品": [game_ids[title] for title in titles],
            })

    if not records:
        raise ValueError("全国図鑑シートにポケモンの行がありません。")
    records.sort(key=lambda record: record["図鑑番号"])
    return catalog_with(records)


def write_catalog(path, catalog):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = None
    try:
        with NamedTemporaryFile(mode="w", encoding="utf-8", newline="\n", dir=path.parent, delete=False) as output:
            temporary = Path(output.name)
            json.dump(catalog, output, ensure_ascii=False, indent=2)
            output.write("\n")
        temporary.replace(path)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--cache", type=Path, help="Directory for source CSV files")
    source.add_argument("--workbook", type=Path, help="Path to the Excel file containing 全国図鑑")
    parser.add_argument("--output", type=Path, default=ASSET)
    args = parser.parse_args()
    try:
        if args.workbook:
            catalog = build_from_workbook(args.workbook)
        else:
            args.cache.mkdir(parents=True, exist_ok=True)
            catalog = build(args.cache)
        write_catalog(args.output, catalog)
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    print(f"{len(catalog['pokemon'])} rows, {len(catalog['games'])} filters: {args.output}")


if __name__ == "__main__":
    main()
