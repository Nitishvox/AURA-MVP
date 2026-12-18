"""Seed reference data: food catalogue, recipes, health references, agent registry."""
from __future__ import annotations

import json
import sqlite3
from pathlib import Path

from app.config import Settings
from app.database.connection import connection

AGENTS = [
    ("supervisor", "intelligence", "Understands requests, routes work and combines results."),
    ("learning_agent", "specialist", "Study logging, learning goals and progress."),
    ("food_agent", "specialist", "Meal logging and South Indian nutrition lookup."),
    ("hydration_agent", "specialist", "Water logging and hydration goals."),
    ("exercise_agent", "specialist", "Activity logging and movement summaries."),
    ("sleep_agent", "specialist", "Sleep logging and consistency."),
    ("schedule_agent", "specialist", "Tasks, reminders and daily planning."),
    ("research_agent", "specialist", "Web research with source links."),
    ("travel_agent", "specialist", "Travel planning and expense logs (not active yet)."),
    ("memory_agent", "specialist", "Stores approved profile facts for future context."),
    ("analytics_agent", "specialist", "Daily summaries and trend snapshots."),
]


def seed_reference_data(settings: Settings) -> None:
    data_dir = settings.data_path
    with connection(settings) as conn:
        _seed_agents(conn)
        foods_path = data_dir / "foods" / "south_indian_foods.json"
        if foods_path.exists():
            _seed_foods(conn, json.loads(foods_path.read_text(encoding="utf-8")))
        recipes_path = data_dir / "recipes" / "recipes.json"
        if recipes_path.exists():
            _seed_recipes(conn, json.loads(recipes_path.read_text(encoding="utf-8")))
        conn.commit()


def _seed_agents(conn: sqlite3.Connection) -> None:
    conn.executemany(
        "INSERT OR REPLACE INTO agent_registry(name, layer, description) VALUES (?, ?, ?)", AGENTS
    )


def _seed_foods(conn: sqlite3.Connection, items: list[dict]) -> None:
    for item in items:
        conn.execute(
            """
            INSERT INTO food_items(
                id, name, category, regions_json, aliases_json, regional_names_json, meal_types_json,
                serving_unit, serving_grams, calories, protein_g, carbs_g, fat_g, fibre_g,
                source, source_url, confidence, recipe, image, data_json
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                name=excluded.name, category=excluded.category, regions_json=excluded.regions_json,
                aliases_json=excluded.aliases_json, regional_names_json=excluded.regional_names_json,
                meal_types_json=excluded.meal_types_json, serving_unit=excluded.serving_unit,
                serving_grams=excluded.serving_grams, calories=excluded.calories,
                protein_g=excluded.protein_g, carbs_g=excluded.carbs_g, fat_g=excluded.fat_g,
                fibre_g=excluded.fibre_g, source=excluded.source, source_url=excluded.source_url,
                confidence=excluded.confidence, recipe=excluded.recipe, image=excluded.image,
                data_json=excluded.data_json
            """,
            (
                item["id"], item["name"], item["category"], json.dumps(item["regions"]),
                json.dumps(item["aliases"]), json.dumps(item["regional_names"], ensure_ascii=False),
                json.dumps(item["meal_types"]), item["serving_unit"], item["serving_grams"],
                item["calories"], item["protein_g"], item["carbs_g"], item["fat_g"], item["fibre_g"],
                item["source"], item.get("source_url"), item["confidence"], item.get("recipe"),
                item.get("image"), json.dumps(item, ensure_ascii=False),
            ),
        )


def _seed_recipes(conn: sqlite3.Connection, recipes: list[dict]) -> None:
    for recipe in recipes:
        conn.execute(
            """
            INSERT OR REPLACE INTO food_recipes(id, food_item_id, name, instructions, servings, source)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (
                recipe["id"], recipe.get("food_item_id"), recipe["name"],
                recipe["instructions"], recipe.get("servings", 1), recipe.get("source"),
            ),
        )
        conn.execute("DELETE FROM food_recipe_ingredients WHERE recipe_id = ?", (recipe["id"],))
        for index, ingredient in enumerate(recipe.get("ingredients", [])):
            conn.execute(
                """
                INSERT INTO food_recipe_ingredients(id, recipe_id, ingredient_name, grams, note)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    f"{recipe['id']}-{index}", recipe["id"], ingredient["name"],
                    ingredient.get("grams"), ingredient.get("note"),
                ),
            )


def ensure_user_defaults(conn: sqlite3.Connection, user_id: str, now_iso: str) -> None:
    """Create per-user preference rows and default tool permissions."""
    conn.execute(
        "INSERT OR IGNORE INTO user_preferences(user_id, updated_at) VALUES (?, ?)", (user_id, now_iso)
    )
    conn.execute(
        "INSERT OR IGNORE INTO hydration_preferences(user_id, updated_at) VALUES (?, ?)", (user_id, now_iso)
    )
    conn.execute(
        "INSERT OR IGNORE INTO notification_preferences(user_id, updated_at) VALUES (?, ?)", (user_id, now_iso)
    )
    for kind in ("health_connect", "location", "research", "notifications"):
        conn.execute(
            "INSERT OR IGNORE INTO consents(id, user_id, kind, granted, updated_at) VALUES (?, ?, ?, 0, ?)",
            (f"consent-{user_id}-{kind}", user_id, kind, now_iso),
        )
    conn.execute(
        "INSERT OR IGNORE INTO agent_permissions(user_id, agent_name, tool_name, allowed, updated_at) VALUES (?, 'food_agent', 'delete_food_log', 0, ?)",
        (user_id, now_iso),
    )
    conn.execute(
        "INSERT OR IGNORE INTO memory_records(id, user_id, kind, content, source, confidence, created_at) VALUES (?, ?, 'profile', ?, 'registration', 1.0, ?)",
        (f"mem-{user_id}-profile", user_id, "User created an AURA account.", now_iso),
    )
