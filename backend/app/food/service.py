"""Food catalogue queries and nutrition helpers. All values are estimates."""
from __future__ import annotations

import json
import re
import sqlite3

DISCLAIMER = "Nutrition values are rounded estimates for reference. They are not exact measurements."


def row_to_food(row: sqlite3.Row) -> dict:
    data = json.loads(row["data_json"])
    data["disclaimer"] = DISCLAIMER
    return data


def search_foods(
    conn: sqlite3.Connection,
    query: str | None = None,
    region: str | None = None,
    category: str | None = None,
    limit: int = 20,
    offset: int = 0,
) -> list[dict]:
    limit = max(1, min(limit, 50))
    offset = max(0, offset)
    clauses: list[str] = []
    params: list[object] = []
    if category:
        clauses.append("LOWER(category) = LOWER(?)")
        params.append(category.strip())
    if region:
        clauses.append("LOWER(regions_json) LIKE LOWER(?)")
        params.append(f'%"{region.strip()}"%')
    if query:
        q = f"%{query.strip()}%"
        clauses.append("(LOWER(name) LIKE LOWER(?) OR LOWER(aliases_json) LIKE LOWER(?) OR LOWER(regional_names_json) LIKE LOWER(?) OR LOWER(category) LIKE LOWER(?))")
        params.extend([q, q, q, q])
    where = f"WHERE {' AND '.join(clauses)}" if clauses else ""
    rows = conn.execute(
        f"SELECT * FROM food_items {where} ORDER BY name LIMIT ?", (*params, limit + offset)
    ).fetchall()
    foods = [row_to_food(row) for row in rows]

    if query:
        needle = query.strip().lower()

        def rank(food: dict) -> tuple[int, int, str]:
            names = [food["name"].lower(), *food.get("aliases", [])]
            if needle in names:
                return (0, 0, food["name"])
            if any(n.startswith(needle) for n in names):
                return (1, 0, food["name"])
            return (2, food.get("serving_grams", 0), food["name"])

        foods.sort(key=rank)
    return foods[offset : offset + limit]


def singularize(text: str) -> str:
    text = re.sub(r"[^a-z0-9\s-]", " ", text.lower()).strip()
    text = re.sub(r"\s+", " ", text)
    return text


def resolve_food(conn: sqlite3.Connection, name: str) -> dict | None:
    """Resolve a spoken food name to one catalogue item. Returns None when ambiguous or unknown."""
    needle = singularize(name)
    if not needle:
        return None
    candidates: list[tuple[int, dict]] = []
    for row in conn.execute("SELECT * FROM food_items"):
        food = row_to_food(row)
        labels = {singularize(food["name"]), *(singularize(a) for a in food.get("aliases", []))}
        labels |= {singularize(v) for v in food.get("regional_names", {}).values()}
        expanded = set()
        for label in labels:
            expanded.add(label)
            if label.endswith("s"):
                expanded.add(label[:-1])
            else:
                expanded.add(label + "s")
        if needle in expanded:
            candidates.append((0, food))
        elif any(needle in label.split() or label in needle.split() for label in expanded if len(label) > 2):
            candidates.append((1, food))
    if not candidates:
        return None
    candidates.sort(key=lambda pair: (pair[0], pair[1]["name"]))
    best_score = candidates[0][0]
    best = [food for score, food in candidates if score == best_score]
    if len(best) == 1:
        return best[0]
    # Prefer an exact name match when several candidates share a fuzzy score.
    exact = [food for food in best if singularize(food["name"]) == needle]
    return exact[0] if len(exact) == 1 else None


def food_with_recipes(conn: sqlite3.Connection, food_id: str) -> dict | None:
    row = conn.execute("SELECT * FROM food_items WHERE id = ?", (food_id,)).fetchone()
    if row is None:
        return None
    food = row_to_food(row)
    recipes = []
    for recipe in conn.execute("SELECT * FROM food_recipes WHERE food_item_id = ?", (food_id,)):
        ingredients = [
            {"name": i["ingredient_name"], "grams": i["grams"], "note": i["note"]}
            for i in conn.execute(
                "SELECT * FROM food_recipe_ingredients WHERE recipe_id = ? ORDER BY id", (recipe["id"],)
            )
        ]
        recipes.append({
            "id": recipe["id"], "name": recipe["name"], "instructions": recipe["instructions"],
            "servings": recipe["servings"], "source": recipe["source"], "ingredients": ingredients,
        })
    food["recipes"] = recipes
    return food
