"""Generate the offline Kotlin food catalogue from data/foods/south_indian_foods.json."""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "data" / "foods" / "south_indian_foods.json"
TARGET = ROOT / "android" / "core" / "common" / "src" / "main" / "kotlin" / "com" / "aura" / "core" / "common" / "FoodCatalog.kt"


def kstr(value: str | None) -> str:
    if value is None:
        return "null"
    escaped = (
        value.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")
        .replace("\n", "\\n").replace("\r", "")
    )
    return f'"{escaped}"'


def klist(values: list[str]) -> str:
    return "listOf(" + ", ".join(kstr(v) for v in values) + ")"


def kmap(values: dict[str, str]) -> str:
    return "mapOf(" + ", ".join(f"{kstr(k)} to {kstr(v)}" for k, v in values.items()) + ")"


def main() -> None:
    foods = json.loads(SOURCE.read_text(encoding="utf-8"))
    lines = [
        "package com.aura.core.common",
        "",
        "/**",
        " * Offline South Indian food catalogue generated from data/foods/south_indian_foods.json.",
        " * Nutrition values are rounded estimates with source attribution. Never present them as exact.",
        " */",
        "object FoodCatalog {",
        "    const val DISCLAIMER = \"Nutrition values are rounded estimates for reference. They are not exact measurements.\"",
        "",
        "    val foods: List<CatalogFood> = listOf(",
    ]
    def kd(value: object) -> str:
        # CatalogFood uses Double fields, so always emit a decimal literal.
        number = float(value)
        return repr(number) if "." in repr(number) or "e" in repr(number) else f"{number}.0"

    for f in foods:
        lines.append(
            "        CatalogFood("
            f"id = {kstr(f['id'])}, name = {kstr(f['name'])}, category = {kstr(f['category'])}, "
            f"regions = {klist(f['regions'])}, aliases = {klist(f['aliases'])}, "
            f"regionalNames = {kmap(f['regional_names'])}, mealTypes = {klist(f['meal_types'])}, "
            f"servingUnit = {kstr(f['serving_unit'])}, servingGrams = {kd(f['serving_grams'])}, "
            f"calories = {kd(f['calories'])}, proteinG = {kd(f['protein_g'])}, carbsG = {kd(f['carbs_g'])}, "
            f"fatG = {kd(f['fat_g'])}, fibreG = {kd(f['fibre_g'])}, source = {kstr(f['source'])}, "
            f"confidence = {kstr(f['confidence'])}, recipe = {kstr(f.get('recipe'))}"
            "),"
        )
    lines += [
        "    )",
        "",
        "    private fun normalize(value: String): String =",
        "        value.lowercase().replace(Regex(\"[^a-z0-9\\\\s-]\"), \" \").replace(Regex(\"\\\\s+\"), \" \").trim()",
        "",
        "    fun byId(id: String): CatalogFood? = foods.firstOrNull { it.id == id }",
        "",
        "    fun search(query: String, region: String? = null): List<CatalogFood> {",
        "        val needle = normalize(query)",
        "        val pool = if (region.isNullOrBlank()) foods else foods.filter { food -> food.regions.any { it.equals(region, true) } }",
        "        if (needle.isBlank()) return pool.sortedBy { it.name }",
        "        return pool.mapNotNull { food ->",
        "            val labels = (listOf(food.name) + food.aliases + food.regionalNames.values).map(::normalize)",
        "            val names = labels.map { it.trimEnd('s') }",
        "            val target = needle.trimEnd('s')",
        "            val score = when {",
        "                names.any { it == target } -> 0",
        "                names.any { it.startsWith(target) || target.startsWith(it) } -> 1",
        "                names.any { it.contains(target) || target.contains(it) } && target.length > 2 -> 2",
        "                else -> null",
        "            }",
        "            score?.let { it to food }",
        "        }.sortedWith(compareBy({ it.first }, { it.second.name })).map { it.second }",
        "    }",
        "",
        "    fun resolve(name: String): CatalogFood? {",
        "        val cleaned = normalize(name).replace(Regex(\"^(some|a|an)\\\\s+\"), \"\")",
        "        if (cleaned.isBlank()) return null",
        "        val target = cleaned.trimEnd('s')",
        "        val exact = foods.filter { food ->",
        "            (listOf(food.name) + food.aliases + food.regionalNames.values).any { label ->",
        "                val n = normalize(label).trimEnd('s')",
        "                n == target",
        "            }",
        "        }",
        "        if (exact.size == 1) return exact.first()",
        "        if (exact.size > 1) return null",
        "        val partial = foods.filter { food ->",
        "            (listOf(food.name) + food.aliases).any { label ->",
        "                val words = normalize(label).split(' ')",
        "                normalize(cleaned) in words || (normalize(label).length > 2 && normalize(label) in normalize(cleaned).split(' '))",
        "            }",
        "        }",
        "        return partial.singleOrNull()",
        "    }",
        "}",
        "",
    ]
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    TARGET.write_text("\n".join(lines), encoding="utf-8")
    print(f"Wrote {len(foods)} foods to {TARGET}")


if __name__ == "__main__":
    main()
