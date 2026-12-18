"""Typed tool inputs. The gateway validates every AI-proposed action with these models."""
from __future__ import annotations

from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, Field

MealType = Literal["breakfast", "lunch", "dinner", "snack"]
ActivityType = Literal["walking", "running", "cycling", "strength_training", "yoga", "stretching", "mobility", "other"]


class LogWaterArgs(BaseModel):
    amount_ml: float = Field(gt=0, le=1500, description="Amount of plain water in millilitres.")
    logged_at: datetime | None = Field(default=None, description="ISO-8601 time. Omit to log now.")
    source: Literal["assistant", "manual", "voice"] = "assistant"


class LogFoodArgs(BaseModel):
    food_name: str = Field(min_length=2, max_length=80, description="Food name from the AURA catalogue, e.g. idli or masala dosa.")
    quantity: float = Field(default=1, gt=0, le=20, description="Number of servings.")
    meal_type: MealType | None = Field(default=None)
    logged_at: datetime | None = None
    source: Literal["assistant", "manual", "voice", "photo"] = "assistant"
    notes: str | None = Field(default=None, max_length=240)


class LogStudyArgs(BaseModel):
    subject: str = Field(min_length=1, max_length=80)
    topic: str | None = Field(default=None, max_length=160)
    duration_min: int = Field(ge=1, le=720)
    studied_at: datetime | None = None
    notes: str | None = Field(default=None, max_length=240)


class LogExerciseArgs(BaseModel):
    activity_type: ActivityType
    duration_min: int = Field(ge=1, le=600)
    intensity: Literal["light", "moderate", "vigorous"] = "moderate"
    notes: str | None = Field(default=None, max_length=240)
    logged_at: datetime | None = None


class LogSleepArgs(BaseModel):
    duration_min: int = Field(ge=30, le=960, description="Total sleep duration in minutes.")
    quality: int | None = Field(default=None, ge=1, le=5, description="Self-reported quality from 1 (poor) to 5 (great).")
    sleep_start: datetime | None = None
    wake_time: datetime | None = None
    notes: str | None = Field(default=None, max_length=240)


class CreateTaskArgs(BaseModel):
    title: str = Field(min_length=1, max_length=160)
    due_at: datetime | None = None
    priority: Literal["low", "normal", "high"] = "normal"
    notes: str | None = Field(default=None, max_length=240)


class CompleteTaskArgs(BaseModel):
    title_query: str = Field(min_length=2, max_length=160, description="Part of the pending task title.")


class GetSummaryArgs(BaseModel):
    local_date: date | None = Field(default=None, description="Local calendar date (YYYY-MM-DD). Omit for today.")


class SearchFoodArgs(BaseModel):
    query: str = Field(min_length=1, max_length=80)
    region: str | None = Field(default=None, max_length=40)
    limit: int = Field(default=5, ge=1, le=10)


class WebSearchArgs(BaseModel):
    query: str = Field(min_length=2, max_length=300)
    max_results: int = Field(default=4, ge=1, le=5)


class RememberFactArgs(BaseModel):
    content: str = Field(min_length=3, max_length=300, description="A user-approved fact or preference worth remembering.")


class SuggestScheduleArgs(BaseModel):
    local_date: date | None = None
    wake_time: str = Field(default="07:00", pattern=r"^([01]\d|2[0-3]):[0-5]\d$")
