#!/usr/bin/env python3
"""Turn a USDA FoodData Central CSV download (FNDDS survey foods or SR Legacy) into Kit's compact food list.

Output: one food per line, tab separated:
  name, kcal per 100 g, protein g per 100 g, carbs g per 100 g, fat g per 100 g, portions
where portions is "description=grams" joined with "|". USDA data is public domain.
"""
import csv, sys, os, re, collections


def main(src_dir, out_path):
    csv.field_size_limit(10**8)
    def rows(name):
        for root, _, files in os.walk(src_dir):
            if name in files:
                with open(os.path.join(root, name), newline="", encoding="utf-8") as f:
                    yield from csv.DictReader(f)
                return
        raise SystemExit(f"{name} not found under {src_dir}")

    # Find the nutrient ids by name, so the script doesn't depend on one release's numbering.
    energy, protein, fat, carbs = set(), set(), set(), set()
    for r in rows("nutrient.csv"):
        r = {k.lstrip("\ufeff"): v for k, v in r.items()}
        name, unit = (r.get("name") or "").strip().lower(), (r.get("unit_name") or "").strip().upper()
        # Survey foods (FNDDS) refer to nutrients by their old number (208 for energy), others by id.
        ids = {(r.get("id") or "").strip(), (r.get("nutrient_nbr") or "").strip().split(".")[0]} - {""}
        if name.startswith("energy") and unit == "KCAL":
            energy |= ids
        elif name == "protein":
            protein |= ids
        elif name == "total lipid (fat)":
            fat |= ids
        elif name == "carbohydrate, by difference":
            carbs |= ids
    print("nutrient ids:", energy, protein, fat, carbs)
    for name in ("food_nutrient.csv", "food_portion.csv", "nutrient.csv"):
        for i, r in enumerate(rows(name)):
            print(name, dict(list(r.items())[:8]))
            if i >= 1:
                break

    foods = {}
    for r in rows("food.csv"):
        if r["data_type"] in ("survey_fndds_food", "sr_legacy_food", "foundation_food"):
            foods[r["fdc_id"]] = r["description"].strip()
    print(f"foods: {len(foods)}")

    nut = collections.defaultdict(dict)
    for r in rows("food_nutrient.csv"):
        fid = r["fdc_id"]
        if fid not in foods:
            continue
        n = r["nutrient_id"]
        key = "kcal" if n in energy else "p" if n in protein else "f" if n in fat else "c" if n in carbs else None
        if key and r.get("amount"):
            if key in nut[fid]:
                continue
            nut[fid][key] = float(r["amount"])

    portions = collections.defaultdict(list)
    for r in rows("food_portion.csv"):
        fid = r["fdc_id"]
        if fid not in foods:
            continue
        try:
            g = float(r.get("gram_weight") or 0)
        except ValueError:
            continue
        if g <= 0:
            continue
        desc = (r.get("portion_description") or "").strip()
        if not desc or desc.lower() in ("quantity not specified", "unknown"):
            amount = (r.get("amount") or "").strip()
            mod = (r.get("modifier") or "").strip()
            if mod.isdigit():
                mod = ""
            desc = " ".join(x for x in (amount, mod) if x and x != "0")
        desc = re.sub(r"[\t|=]", " ", desc).strip()
        if desc and len(portions[fid]) < 6:
            portions[fid].append(f"{desc}={g:g}")

    kept = 0
    with open(out_path, "w", encoding="utf-8") as out:
        for fid, name in sorted(foods.items(), key=lambda kv: kv[1].lower()):
            n = nut.get(fid, {})
            if "kcal" not in n:
                continue
            name = re.sub(r"[\t\n]", " ", name)
            out.write("\t".join([
                name, f"{n['kcal']:g}", f"{n.get('p', 0):g}", f"{n.get('c', 0):g}", f"{n.get('f', 0):g}",
                "|".join(portions.get(fid, [])),
            ]) + "\n")
            kept += 1
    print(f"kept: {kept}, bytes: {os.path.getsize(out_path)}")

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
