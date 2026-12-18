"""Built-in specialist agents. These give AURA a reliable offline assistant for
common logging flows and summaries when no LLM credential is configured or when
the provider is unavailable. With Groq active, the supervisor can propose the
same tools through the LLM path instead.
"""
from __future__ import annotations

import re
from datetime import datetime, time, timedelta, timezone

from app.agents.base import AgentContext, AgentPlan, BaseAgent, ProposedAction
from app.agents.parsing import (
    clean_sentence, infer_meal, normalize_text, parse_duration_minutes, parse_food_phrase,
)

SUMMARY_WORDS = ("summary", "status", "how much", "how many", "how long", "how am i", "how did i",
                 "did i", "have i", "progress", "today's", "today")


def _is_summary_question(text: str, domain_words: tuple[str, ...]) -> bool:
    return any(word in text for word in domain_words) and any(word in text for word in SUMMARY_WORDS)


class RuleAgent(BaseAgent):
    async def understand(self, request: str, context: AgentContext) -> AgentPlan | None:
        return self.analyse(normalize_text(request), request, context)

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:  # pragma: no cover - overridden
        return None


class HydrationAgent(RuleAgent):
    name = "hydration_agent"
    tool_names = ("log_water", "get_daily_summary")
    WATER_RE = re.compile(
        r"\b(?:drank|drink|had|log(?:ged)?|add(?:ed)?|finished|taken?)\s+(?:about\s+)?"
        r"(\d+(?:\.\d+)?)\s*(ml|millilit(?:er|re)s?|l|lit(?:er|re)s?|glass(?:es)?|cups?)\b(.*)$"
    )
    WATER_LOG_RE = re.compile(
        r"\b(?:log|add)\s+water\s+(\d+(?:\.\d+)?)\s*(ml|millilit(?:er|re)s?|l|lit(?:er|re)s?|glass(?:es)?|cups?)\b"
    )
    OTHER_DRINKS = re.compile(r"\b(?:coffee|tea|chai|juice|milk|lassi|buttermilk|soup|broth|shake|soda)\b")

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        match = self.WATER_RE.search(text) or self.WATER_LOG_RE.search(text)
        if match:
            if self.OTHER_DRINKS.search(text):
                return None
            unit = match.group(2)
            if unit.startswith(("glass", "cup")) and "water" not in text:
                return None
            value = float(match.group(1))
            if unit.startswith("ml") or unit.startswith("millilit"):
                ml = value
            elif unit.startswith("l"):
                ml = value * 1000
            else:
                ml = value * context.glass_ml
            if ml <= 0:
                return None
            return AgentPlan(
                intent="log_water", actions=[ProposedAction("log_water", {"amount_ml": round(ml, 1), "source": "assistant"})]
            )
        if _is_summary_question(text, ("water", "hydration", "drank", "drink")):
            return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])
        return None


class LearningAgent(RuleAgent):
    name = "learning_agent"
    tool_names = ("log_study_session", "get_daily_summary")
    SUBJECT_RE = re.compile(
        r"\b(?:studied|study|learned|learnt|revised|read)\s+(.+?)\s+for\s+"
        r"(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b(.*)$"
    )
    NO_SUBJECT_RE = re.compile(
        r"\b(?:studied|study|revised|read|learned|learnt)\s+for\s+(\d+(?:\.\d+)?)\s*"
        r"(hours?|hrs?|h|minutes?|mins?|m)\b(.*)$"
    )
    TOPIC_RE = re.compile(
        r"\b(?:completed|finished|covered|learned|learnt|revised|practiced|practised)\s+(.+)$"
    )

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        match = self.SUBJECT_RE.search(text)
        if match:
            subject = clean_sentence(match.group(1))
            subject = re.sub(r"^(?:i|about|on)\s+", "", subject).strip()
            if subject and len(subject) <= 80:
                duration = parse_duration_minutes(match.group(2), match.group(3))
                rest = match.group(4) or ""
                topic_match = self.TOPIC_RE.search(rest)
                topic = clean_sentence(topic_match.group(1))[:160] if topic_match else None
                return AgentPlan(
                    intent="log_study_session",
                    actions=[ProposedAction("log_study_session", {
                        "subject": subject.title() if subject.islower() else subject,
                        "topic": topic, "duration_min": duration,
                    })],
                )
        no_subject = self.NO_SUBJECT_RE.search(text)
        if no_subject:
            duration = parse_duration_minutes(no_subject.group(1), no_subject.group(2))
            rest = clean_sentence(no_subject.group(3) or "")
            topic_match = self.TOPIC_RE.search(rest)
            extra = f" and {clean_sentence(topic_match.group(0))}" if topic_match else ""
            return AgentPlan(
                intent="study_needs_subject", reply_direct=(
                    f"Got it: {duration} minutes of study{extra}. Which subject should I log it under? "
                    "For example: \"I studied Python for 120 minutes\"."
                ),
            )
        if _is_summary_question(text, ("study", "studied", "learning", "learned")):
            return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])
        return None


class ExerciseAgent(RuleAgent):
    name = "exercise_agent"
    tool_names = ("log_exercise", "get_daily_summary")
    WENT_RE = re.compile(
        r"\bwent for a (walk|run|cycle|swim|jog)\b(?:\s+for\s+(\d+(?:\.\d+)?)\s*"
        r"(hours?|hrs?|h|minutes?|mins?|m))?\b(.*)$"
    )
    ACT_RE = re.compile(
        r"^(?:i\s+)?(?:walked|ran|cycled|swam|jogged|did|completed|finished|practiced|practised)\s+"
        r"(.+?)(?:\s+for\s+(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m))?\b(.*)$"
    )
    INNER_DURATION_RE = re.compile(r"(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b\s*(?:of\s+)?(.*)$")

    @staticmethod
    def _activity(text: str) -> str:
        if re.search(r"\b(?:walk|stroll)\b", text):
            return "walking"
        if re.search(r"\b(?:run|jog)\b", text):
            return "running"
        if re.search(r"\b(?:cycl|bike|bicycl)", text):
            return "cycling"
        if "yoga" in text:
            return "yoga"
        if "stretch" in text:
            return "stretching"
        if "mobility" in text:
            return "mobility"
        if re.search(r"\b(?:gym|weight|strength|push-?up|squat|lift|resist|workout)\b", text):
            return "strength_training"
        return "other"

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        if re.match(r"^(?:did|do|does|have|has|can|should)\s+(?:i|you|we)\b", text):
            if _is_summary_question(text, ("exercise", "activity", "workout", "walk", "run", "active")):
                return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])
            return None
        if _is_summary_question(text, ("exercise", "activity", "workout", "walk", "run", "walked", "exercised")):
            return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])

        activity_text = ""
        duration: int | None = None
        match = self.WENT_RE.search(text)
        if match:
            activity_text = match.group(1)
            if match.group(2):
                duration = parse_duration_minutes(match.group(2), match.group(3))
        else:
            match = self.ACT_RE.match(text)
            if not match:
                return None
            activity_text = match.group(1).strip()
            if match.group(2):
                duration = parse_duration_minutes(match.group(2), match.group(3))
                activity_text = f"{activity_text} {match.group(4) or ''}".strip()
            if re.match(r"^(?:you|it|that|this|anything|something)$", activity_text):
                return None
            if duration is None:
                inner = self.INNER_DURATION_RE.search(activity_text)
                if inner:
                    duration = parse_duration_minutes(inner.group(1), inner.group(2))
                    activity_text = inner.group(3).strip()
            if not activity_text or len(activity_text) > 80:
                return None

        activity = self._activity(activity_text)
        inferred = duration is None
        duration = duration or 30
        intensity = "moderate"
        if re.search(r"\b(?:vigorous|intense|hard|fast|sprint)\b", text):
            intensity = "vigorous"
        elif re.search(r"\b(?:light|easy|gentle|slow)\b", text):
            intensity = "light"
        plan = AgentPlan(
            intent="log_exercise",
            actions=[ProposedAction("log_exercise", {
                "activity_type": activity, "duration_min": max(1, min(duration, 600)), "intensity": intensity,
            })],
        )
        if inferred:
            plan.reply_hint = "I assumed 30 minutes. Tell me the duration if it was different."
        return plan


class SleepAgent(RuleAgent):
    name = "sleep_agent"
    tool_names = ("log_sleep", "get_daily_summary")
    SLEEP_RE = re.compile(
        r"\b(?:slept|sleep|sleeping)\s+(?:(?:well|okay|ok|badly|poorly|great|deeply)\s+)?(?:for\s+)?"
        r"(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b"
        r"(?:\s*(?:and\s+)?(\d+)\s*(minutes?|mins?|m)\b)?(.*)$"
    )

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        match = self.SLEEP_RE.search(text)
        if match:
            duration = parse_duration_minutes(match.group(1), match.group(2))
            if match.group(3) and match.group(4):
                duration += int(match.group(3))
            if not 30 <= duration <= 960:
                return AgentPlan(
                    intent="sleep_invalid",
                    reply_direct="Sleep duration should be between 30 minutes and 16 hours. Please check the number.",
                )
            quality = None
            if re.search(r"\b(?:excellent|amazing|perfect)\b", text):
                quality = 5
            elif re.search(r"\b(?:good|great|well|refreshed)\b", text):
                quality = 4
            elif re.search(r"\b(?:okay|ok|fine|average|decent)\b", text):
                quality = 3
            elif re.search(r"\b(?:poor|bad|badly|poorly|restless)\b", text):
                quality = 2
            elif re.search(r"\b(?:terrible|awful|worst)\b", text):
                quality = 1
            args = {"duration_min": duration}
            if quality is not None:
                args["quality"] = quality
            return AgentPlan(intent="log_sleep", actions=[ProposedAction("log_sleep", args)])
        if _is_summary_question(text, ("sleep", "slept", "sleeping")):
            return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])
        return None


class FoodAgent(RuleAgent):
    name = "food_agent"
    tool_names = ("log_food", "search_food", "get_daily_summary")
    NUTRITION_RE = re.compile(
        r"\b(?:how many calories\s+(?:are\s+)?(?:in|does)|calories in|kcal in|"
        r"how much protein\s+(?:is\s+)?in|protein in|carbs in|how many carbs\s+(?:are\s+)?in)\s+(.+?)(?:[?.!]|$)"
    )
    LOG_RE = re.compile(
        r"^(?:i\s+)?(?:ate|eat|had|logged|log|add(?:ed)?|finished|took)\s+(.+?)"
        r"(?:\s+for\s+(breakfast|lunch|dinner|snack))?\s*[.!]?$"
    )
    TRAILING_TIME_RE = re.compile(
        r"\s+(?:today|now|just now|this morning|this afternoon|this evening|tonight)$"
    )

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        nutrition = self.NUTRITION_RE.search(text)
        if nutrition:
            query = clean_sentence(nutrition.group(1))
            if query:
                return AgentPlan(intent="search_food", actions=[ProposedAction("search_food", {"query": query[:80]})])
        if re.search(r"\b(?:what did i eat|how many calories did i eat|calories today|calories so far|"
                     r"food summary|nutrition summary|meal summary|what have i eaten)\b", text):
            return AgentPlan(intent="daily_summary", actions=[ProposedAction("get_daily_summary", {})])
        match = self.LOG_RE.match(text)
        if not match:
            return None
        phrase = self.TRAILING_TIME_RE.sub("", match.group(1).strip())
        meal = match.group(2)
        quantity, name = parse_food_phrase(phrase)
        if not name or len(name) < 2 or len(name) > 80:
            return None
        args = {"food_name": name[:80], "quantity": min(max(quantity, 0.25), 20), "source": "assistant"}
        args["meal_type"] = meal or infer_meal(context.local_now.hour)
        return AgentPlan(intent="log_food", actions=[ProposedAction("log_food", args)])


class ScheduleAgent(RuleAgent):
    name = "schedule_agent"
    tool_names = ("create_task", "complete_task", "suggest_schedule")
    ADD_RE = re.compile(
        r"^(?:please\s+)?(?:remind me(?:\s+to)?|add (?:a )?task(?:\s+to)?|add to(?:-| )?do(?:\s+list)?|"
        r"todo|to-do|task)[:\s]+(.+)$"
    )
    DONE_RE = re.compile(
        r"^(?:mark|complete|finish|done with|i finished)\s+(.+?)(?:\s+as\s+done|\s+done)?\s*[.!]?$"
    )
    TIME_RE = re.compile(
        r"\s+(?:at|by|before)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(today|tomorrow))?\s*[.!]?$"
    )
    PLAN_RE = re.compile(
        r"\b(?:plan|suggest|make|create|build|show)\b.*\b(?:day|schedule|timetable|routine|plan)\b"
    )

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        add = self.ADD_RE.match(text)
        if add:
            body = add.group(1).strip()
            due_local: datetime | None = None
            time_match = self.TIME_RE.search(body)
            if time_match:
                hour = int(time_match.group(1))
                minute = int(time_match.group(2) or 0)
                meridiem = time_match.group(3)
                dayword = time_match.group(4)
                if hour > 23 or minute > 59:
                    time_match = None
                else:
                    if meridiem == "pm" and hour < 12:
                        hour += 12
                    elif meridiem == "am" and hour == 12:
                        hour = 0
                    day = context.local_now.date()
                    if dayword == "tomorrow":
                        day = day + timedelta(days=1)
                    due_local = datetime.combine(day, time(hour, minute), tzinfo=context.local_now.tzinfo)
                    body = body[: time_match.start()].strip()
            if not body:
                return None
            title = body[:160]
            args: dict = {"title": title, "priority": "high" if re.search(r"\b(?:urgent|important|asap)\b", text) else "normal"}
            if due_local is not None:
                args["due_at"] = due_local.astimezone(timezone.utc).isoformat()
            return AgentPlan(intent="create_task", actions=[ProposedAction("create_task", args)])

        done = self.DONE_RE.match(text)
        if done:
            title_query = clean_sentence(done.group(1))
            if len(title_query) >= 2:
                return AgentPlan(
                    intent="complete_task",
                    actions=[ProposedAction("complete_task", {"title_query": title_query[:160]})],
                )

        if self.PLAN_RE.search(text) or text.strip("?.!") in {"plan my day", "my timetable", "daily plan", "suggest a timetable", "my schedule"}:
            return AgentPlan(intent="suggest_schedule", actions=[ProposedAction("suggest_schedule", {})])
        return None


class ResearchAgent(RuleAgent):
    name = "research_agent"
    tool_names = ("web_search",)
    EXPLICIT_RE = re.compile(
        r"^(?:please\s+)?(?:search(?:\s+the\s+web)?(?:\s+for)?|research|look up|google|find(?: out)? about)\s+(.+?)(?:[?.!]|$)"
    )
    PERSONAL_RE = re.compile(r"\b(?:i|me|my|mine|we|our|aura)\b")

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        explicit = self.EXPLICIT_RE.match(text)
        if explicit:
            query = clean_sentence(explicit.group(1))
            if query:
                return AgentPlan(intent="web_search", actions=[ProposedAction("web_search", {"query": query[:300]})])
        stripped = text.strip()
        if stripped.endswith("?") and re.match(r"^(?:what|who|when|where|why|how)\b", stripped) and not self.PERSONAL_RE.search(stripped):
            query = clean_sentence(stripped)
            if len(query) >= 4:
                return AgentPlan(intent="web_search", actions=[ProposedAction("web_search", {"query": query[:300]})])
        return None


class MemoryAgent(RuleAgent):
    name = "memory_agent"
    tool_names = ("remember_fact",)
    REMEMBER_RE = re.compile(
        r"^(?:remember that|remember this[:\s]+|keep in mind(?: that)?|note that|remember)\s+(?!to\b)(.+?)\s*[.!]?$"
    )

    def analyse(self, text: str, raw: str, context: AgentContext) -> AgentPlan | None:
        match = self.REMEMBER_RE.match(text)
        if not match:
            return None
        content = clean_sentence(match.group(1))
        if len(content) < 3:
            return None
        return AgentPlan(intent="remember_fact", actions=[ProposedAction("remember_fact", {"content": content[:300]})])


class AnalyticsAgent(RuleAgent):
    name = "analytics_agent"
    tool_names = ("get_daily_summary",)
