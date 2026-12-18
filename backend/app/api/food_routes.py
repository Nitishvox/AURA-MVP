"""Food catalogue endpoints."""
from __future__ import annotations

import sqlite3

from fastapi import APIRouter, Depends, HTTPException, Query

from app.auth.dependencies import get_current_user, get_db
from app.food.service import DISCLAIMER, food_with_recipes, search_foods

router = APIRouter(prefix="/food", tags=["food"])


@router.get("/search")
def food_search(
    q: str | None = Query(default=None, max_length=80),
    region: str | None = Query(default=None, max_length=40),
    category: str | None = Query(default=None, max_length=40),
    limit: int = Query(default=20, ge=1, le=50),
    offset: int = Query(default=0, ge=0),
    conn: sqlite3.Connection = Depends(get_db),
    _user: dict = Depends(get_current_user),
):
    items = search_foods(conn, q, region, category, limit, offset)
    return {"items": items, "count": len(items), "disclaimer": DISCLAIMER}


@router.get("/items/{food_id}")
def food_item(
    food_id: str,
    conn: sqlite3.Connection = Depends(get_db),
    _user: dict = Depends(get_current_user),
):
    food = food_with_recipes(conn, food_id)
    if food is None:
        raise HTTPException(status_code=404, detail="Food item not found.")
    return food


@router.get("/regions")
def regions(_user: dict = Depends(get_current_user)):
    return {"regions": ["Tamil Nadu", "Kerala", "Karnataka", "Andhra Pradesh", "Telangana"]}
