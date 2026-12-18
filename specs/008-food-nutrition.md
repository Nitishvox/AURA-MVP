# 008 — Food and nutrition

## Requirements
Provide a South Indian catalogue for Tamil Nadu, Kerala, Karnataka, Andhra Pradesh and Telangana covering breakfast, lunch, dinner, snacks, beverages, homemade and restaurant dishes. Each record carries regional names, category, serving unit/grams, calories, protein, carbohydrates, fat, fibre, image, source, recipe and confidence. Support voice/text logging, photo logging, corrections, recipes and restaurants. Never present estimates as exact.

## Implemented
- `data/foods/south_indian_foods.json`: 100 dishes with regions, aliases, regional names, meal types, serving sizes, macros, source, confidence `estimate` and recipes. Coverage includes Tamil Nadu, Kerala, Karnataka, Andhra Pradesh and Telangana breakfasts, rice dishes, curries, poriyals, snacks, sweets and beverages. Values are AURA prototype estimates informed by reference ranges (ICMR-NIN IFCT 2017; USDA FoodData Central) and must be reviewed before production use.
- `scripts/build_food_catalog.py` generates backend seed rows; `scripts/generate_android_food_catalog.py` generates offline `FoodCatalog.kt`.
- Backend: `food_items`, `food_recipes`, `food_recipe_ingredients`, `food_logs`, `restaurants` tables; `/api/v1/food/search`; `log_food` tool with gram/quantity scaling, calorie/macro calculation, meal inference and estimates disclaimer; Food Agent parser for "I ate 2 idlis for breakfast" and nutrition lookups.
- Android `FoodScreen`:
  - "Today intake" card with total calories, macro pills (protein, carbs, fat, fibre) and the day's meal total.
  - Every entry logged today, grouped by meal, with quantity and calories.
  - Search across the full catalogue (any meal), region filter chips, meal filter chips and a clear-filters action.
  - Expandable food card with an inline quantity stepper, quick quantity chips (0.5, 1, 1.5, 2), a meal choice (Breakfast, Lunch, Dinner, Snack, default by local time), a live calorie/macro estimate for the selected quantity and an Add button.
  - Logging saves the chosen quantity and meal, labels the entry as an estimate, and refreshes today's totals immediately.
- `FoodCatalog` offline lookup; local assistant food logging.
- Recipe data: three sample recipes in `data/recipes/recipes.json`; recipe endpoint/UI and ingredient-level cooking calculations are limited.
- Restaurant/hotel name, price and portion notes and corrections are not implemented in the UI; packaged foods and food photographs are not included. The schema reserves image and source fields.

## Not implemented
Photo-based meal logging, barcode/packaged products, restaurant logging UI, user corrections audit UI, full recipe ingredient calculations and reviewed IFCT/USDA values.
