package com.aura.app

import com.aura.core.common.CatalogFood
import com.aura.core.common.DailyMetrics
import com.aura.core.common.FoodCatalog
import com.aura.core.common.Scoring
import com.aura.core.common.TaskItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

sealed interface LocalOp {
    data class Water(val amountMl: Double) : LocalOp
    data class Food(val food: CatalogFood, val quantity: Double, val mealType: String) : LocalOp
    data class Study(val subject: String, val topic: String?, val minutes: Int) : LocalOp
    data class Exercise(val type: String, val minutes: Int, val intensity: String, val assumedDuration: Boolean) : LocalOp
    data class Sleep(val minutes: Int, val quality: Int?) : LocalOp
    data class AddTask(val title: String, val dueAt: Long?, val priority: String = "normal") : LocalOp
    data class CompleteTask(val query: String) : LocalOp
}

data class LocalOutcome(val reply: String? = null, val ops: List<LocalOp> = emptyList())

/**
 * Deterministic on-device assistant used when no account or server is available.
 * It covers the most common logging flows so records are never lost offline.
 */
object LocalAssistant {
    private val numberWords = listOf(
        "twelve" to "12", "eleven" to "11", "seven" to "7", "eight" to "8", "three" to "3",
        "four" to "4", "five" to "5", "six" to "6", "nine" to "9", "ten" to "10", "two" to "2", "one" to "1",
        "fifteen" to "15", "twenty" to "20", "thirty" to "30", "forty" to "40", "forty-five" to "45",
        "forty five" to "45", "fifty" to "50", "sixty" to "60", "ninety" to "90",
    )
    private val waterRegex = Regex(
        """\b(?:drank|drink|had|log(?:ged)?|add(?:ed)?|finished|taken?)\s+(?:about\s+)?(\d+(?:\.\d+)?)\s*(ml|millilit(?:er|re)s?|l|lit(?:er|re)s?|glass(?:es)?|cups?)\b(.*)$"""
    )
    private val waterLogRegex = Regex(
        """\b(?:log|add)\s+water\s+(\d+(?:\.\d+)?)\s*(ml|millilit(?:er|re)s?|l|lit(?:er|re)s?|glass(?:es)?|cups?)\b"""
    )
    private val otherDrinks = Regex("""\b(?:coffee|tea|chai|juice|milk|lassi|buttermilk|soup|broth|shake|soda)\b""")
    private val studySubjectRegex = Regex(
        """\b(?:studied|study|learned|learnt|revised|read)\s+(.+?)\s+for\s+(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b(.*)$"""
    )
    private val studyNoSubjectRegex = Regex(
        """\b(?:studied|study|revised|read|learned|learnt)\s+for\s+(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b(.*)$"""
    )
    private val topicRegex = Regex("""\b(?:completed|finished|covered|learned|learnt|revised|practiced|practised)\s+(.+)$""")
    private val wentForRegex = Regex(
        """\bwent for a (walk|run|cycle|swim|jog)\b(?:\s+for\s+(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m))?\b(.*)$"""
    )
    private val exerciseRegex = Regex(
        """^(?:i\s+)?(?:walked|ran|cycled|swam|jogged|did|completed|finished|practiced|practised)\s+(.+?)(?:\s+for\s+(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m))?\b(.*)$"""
    )
    private val innerDurationRegex = Regex("""(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b\s*(?:of\s+)?(.*)$""")
    private val sleepRegex = Regex(
        """\b(?:slept|sleep|sleeping)\s+(?:(?:well|okay|ok|badly|poorly|great|deeply)\s+)?(?:for\s+)?(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b(?:\s*(?:and\s+)?(\d+)\s*(minutes?|mins?|m)\b)?(.*)$"""
    )
    private val foodLogRegex = Regex(
        """^(?:i\s+)?(?:ate|eat|had|logged|log|add(?:ed)?|finished|took)\s+(.+?)(?:\s+for\s+(breakfast|lunch|dinner|snack))?\s*[.!]?$"""
    )
    private val nutritionRegex = Regex(
        """\b(?:how many calories\s+(?:are\s+)?(?:in|does)|calories in|kcal in|how much protein\s+(?:is\s+)?in|protein in|carbs in|how many carbs\s+(?:are\s+)?in)\s+(.+?)(?:[?.!]|$)"""
    )
    private val trailingTimeRegex = Regex("""\s+(?:today|now|just now|this morning|this afternoon|this evening|tonight)$""")
    private val quantityRegex = Regex(
        """^(?:(\d+(?:\.\d+)?)\s+)?(?:(piece|pieces|bowl|bowls|plate|plates|cup|cups|glass|glasses|slice|slices|serving|servings|packet|packets)\s+)?(?:of\s+)?(.+)$"""
    )
    private val addTaskRegex = Regex(
        """^(?:please\s+)?(?:remind me(?:\s+to)?|add (?:a )?task(?:\s+to)?|add to(?:-| )?do(?:\s+list)?|todo|to-do|task)[:\s]+(.+)$"""
    )
    private val doneRegex = Regex("""^(?:mark|complete|finish|done with|i finished)\s+(.+?)(?:\s+as\s+done|\s+done)?\s*[.!]?$""")
    private val timeRegex = Regex("""\s+(?:at|by|before)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(today|tomorrow))?\s*[.!]?$""")
    private val planRegex = Regex("""\b(?:plan|suggest|make|create|build|show)\b.*\b(?:day|schedule|timetable|routine|plan)\b""")
    private val summaryRegex = Regex("""\b(?:summary|overview|daily report|how am i doing)\b""")

    private val fallback = "I can log water, meals, study, exercise and sleep; add or complete tasks; suggest a day plan; " +
        "and show a daily summary. Try: \"I studied Python for 2 hours and completed inheritance\" or \"I drank 500 ml water\"."

    private fun normalize(raw: String): String {
        var text = raw.trim().lowercase().replace(Regex("\\s+"), " ")
        val phrases = listOf(
            Regex("\\bhalf an hour\\b") to "30 minutes",
            Regex("\\bhalf hour\\b") to "30 minutes",
            Regex("\\bone and a half hours?\\b") to "90 minutes",
            Regex("\\bhalf (a )?(plate|bowl|cup|glass|serving|packet)\\b") to "0.5 $2",
            Regex("\\ban hour\\b") to "1 hour",
            Regex("\\ba glass of water\\b") to "1 glass of water",
            Regex("\\ba cup of water\\b") to "1 cup of water",
            Regex("\\ba (plate|bowl|cup|glass|piece|slice|serving|packet) of\\b") to "1 $1 of",
        )
        phrases.forEach { (regex, replacement) -> text = regex.replace(text, replacement) }
        numberWords.forEach { (word, number) ->
            text = Regex("\\b${Regex.escape(word)}\\b").replace(text, number)
        }
        return text
    }

    private fun durationMinutes(value: String, unit: String): Int {
        val base = value.toDoubleOrNull() ?: 0.0
        val minutes = if (unit.startsWith("h")) base * 60 else base
        return minutes.toInt().coerceAtLeast(1)
    }

    private fun clean(text: String): String = text.trim().trim('.', '!', '?').trim()

    private fun inferMeal(): String = when (LocalTime.now().hour) {
        in 5..10 -> "breakfast"
        in 11..14 -> "lunch"
        in 15..17 -> "snack"
        else -> "dinner"
    }

    fun parse(
        raw: String,
        now: Long,
        metrics: DailyMetrics,
        glassMl: Double,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalOutcome {
        val text = normalize(raw)
        val bare = text.trim(' ', '.', '!', '?')

        if (bare in setOf("hi", "hello", "hey", "namaste", "hi aura", "hello aura", "good morning", "good afternoon", "good evening")) {
            return LocalOutcome(reply = "Hi! I can log water, meals, study, exercise and sleep, add tasks, suggest a day plan, or show your summary. What would you like to do?")
        }

        // Water
        val water = waterRegex.find(text) ?: waterLogRegex.find(text)
        if (water != null && !otherDrinks.containsMatchIn(text)) {
            val unit = water.groupValues[2]
            if (!(unit.startsWith("glass") || unit.startsWith("cup")) || "water" in text) {
                val value = water.groupValues[1].toDoubleOrNull() ?: 0.0
                val ml = when {
                    unit.startsWith("ml") || unit.startsWith("millilit") -> value
                    unit.startsWith("l") -> value * 1000
                    else -> value * glassMl
                }
                if (ml > 0) return LocalOutcome(ops = listOf(LocalOp.Water(ml)))
            }
        }

        // Study
        val study = studySubjectRegex.find(text)
        if (study != null) {
            val subject = clean(study.groupValues[1]).replace(Regex("^(?:i|about|on)\\s+"), "").trim()
            if (subject.isNotEmpty() && subject.length <= 80) {
                val topic = topicRegex.find(study.groupValues[4])?.groupValues?.get(1)?.let(::clean)?.take(160)?.ifBlank { null }
                return LocalOutcome(ops = listOf(LocalOp.Study(subject.replaceFirstChar { it.uppercase() }, topic, durationMinutes(study.groupValues[2], study.groupValues[3]))))
            }
        }
        val noSubject = studyNoSubjectRegex.find(text)
        if (noSubject != null) {
            val minutes = durationMinutes(noSubject.groupValues[1], noSubject.groupValues[2])
            val rest = clean(noSubject.groupValues[3])
            val extra = topicRegex.find(rest)?.let { " and ${clean(it.value)}" } ?: ""
            return LocalOutcome(reply = "Got it: $minutes minutes of study$extra. Which subject should I log it under? For example: \"I studied Python for 120 minutes\".")
        }

        // Exercise
        val exerciseQuestion = Regex("^(?:did|do|does|have|has|can|should)\\s+(?:i|you|we)\\b").containsMatchIn(text)
        val exerciseWords = listOf("exercise", "activity", "workout", "walk", "run", "walked", "exercised")
        if (exerciseQuestion && exerciseWords.any { it in text }) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        if (exerciseWords.any { it in text } && listOf("summary", "status", "how much", "how long", "how many", "today").any { it in text } && !text.startsWith("i ")) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        val went = wentForRegex.find(text)
        val exercise = exerciseRegex.matchEntire(text)
        if (went != null || (exercise != null && !exerciseQuestion)) {
            var activityText = ""
            var minutes: Int? = null
            if (went != null) {
                activityText = went.groupValues[1]
                if (went.groupValues[2].isNotEmpty()) minutes = durationMinutes(went.groupValues[2], went.groupValues[3])
            } else if (exercise != null) {
                activityText = exercise.groupValues[1].trim()
                if (exercise.groupValues[2].isNotEmpty()) {
                    minutes = durationMinutes(exercise.groupValues[2], exercise.groupValues[3])
                    activityText = "${activityText} ${exercise.groupValues[4]}".trim()
                }
                if (activityText in setOf("you", "it", "that", "this", "anything", "something")) activityText = ""
                if (minutes == null) {
                    val inner = innerDurationRegex.find(activityText)
                    if (inner != null) {
                        minutes = durationMinutes(inner.groupValues[1], inner.groupValues[2])
                        activityText = inner.groupValues[3].trim()
                    }
                }
            }
            if (activityText.isNotBlank() && activityText.length <= 80) {
                val type = when {
                    Regex("\\b(?:walk|stroll)\\b").containsMatchIn(activityText) -> "walking"
                    Regex("\\b(?:run|jog)\\b").containsMatchIn(activityText) -> "running"
                    Regex("\\b(?:cycl|bike|bicycl)").containsMatchIn(activityText) -> "cycling"
                    "yoga" in activityText -> "yoga"
                    "stretch" in activityText -> "stretching"
                    "mobility" in activityText -> "mobility"
                    Regex("\\b(?:gym|weight|strength|push-?up|squat|lift|resist|workout)\\b").containsMatchIn(activityText) -> "strength_training"
                    else -> "other"
                }
                val intensity = when {
                    Regex("\\b(?:vigorous|intense|hard|fast|sprint)\\b").containsMatchIn(text) -> "vigorous"
                    Regex("\\b(?:light|easy|gentle|slow)\\b").containsMatchIn(text) -> "light"
                    else -> "moderate"
                }
                val assumed = minutes == null
                return LocalOutcome(ops = listOf(LocalOp.Exercise(type, (minutes ?: 30).coerceIn(1, 600), intensity, assumed)))
            }
        }

        // Sleep
        val sleep = sleepRegex.find(text)
        if (sleep != null) {
            var minutes = durationMinutes(sleep.groupValues[1], sleep.groupValues[2])
            if (sleep.groupValues[3].isNotEmpty() && sleep.groupValues[4].isNotEmpty()) minutes += sleep.groupValues[3].toInt()
            if (minutes !in 30..960) {
                return LocalOutcome(reply = "Sleep duration should be between 30 minutes and 16 hours. Please check the number.")
            }
            val quality = when {
                Regex("\\b(?:excellent|amazing|perfect)\\b").containsMatchIn(text) -> 5
                Regex("\\b(?:good|great|well|refreshed)\\b").containsMatchIn(text) -> 4
                Regex("\\b(?:okay|ok|fine|average|decent)\\b").containsMatchIn(text) -> 3
                Regex("\\b(?:poor|bad|badly|poorly|restless)\\b").containsMatchIn(text) -> 2
                Regex("\\b(?:terrible|awful|worst)\\b").containsMatchIn(text) -> 1
                else -> null
            }
            return LocalOutcome(ops = listOf(LocalOp.Sleep(minutes, quality)))
        }

        // Food nutrition lookup and logging
        val nutrition = nutritionRegex.find(text)
        if (nutrition != null) {
            val query = clean(nutrition.groupValues[1])
            val matches = FoodCatalog.search(query).take(3)
            if (matches.isEmpty()) {
                return LocalOutcome(reply = "No catalogue match for \"$query\". Try a dish name such as idli, dosa, sambar, poha or biryani.")
            }
            val lines = matches.joinToString("; ") {
                "${it.name}: about ${it.calories.toInt()} kcal, ${it.proteinG} g protein, ${it.carbsG} g carbs, ${it.fatG} g fat per ${it.servingUnit}"
            }
            return LocalOutcome(reply = "Estimates from the AURA catalogue — $lines. Values are rounded, not exact.")
        }
        if (Regex("\\b(?:what did i eat|how many calories did i eat|calories today|calories so far|food summary|nutrition summary|what have i eaten)\\b").containsMatchIn(text)) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        val food = foodLogRegex.matchEntire(text)
        if (food != null) {
            val phrase = trailingTimeRegex.replace(food.groupValues[1].trim(), "")
            val meal = food.groupValues[2].ifBlank { inferMeal() }
            val qtyMatch = quantityRegex.matchEntire(phrase)
            var quantity = 1.0
            var name = phrase
            if (qtyMatch != null) {
                quantity = qtyMatch.groupValues[1].toDoubleOrNull() ?: 1.0
                name = qtyMatch.groupValues[3].trim()
            }
            name = name.replace(Regex("^(?:some|a|an)\\s+"), "").trim()
            if (name.length in 2..80) {
                val catalogFood = FoodCatalog.resolve(name)
                if (catalogFood != null) {
                    return LocalOutcome(ops = listOf(LocalOp.Food(catalogFood, quantity.coerceIn(0.25, 20.0), meal)))
                }
                return LocalOutcome(reply = "I could not find \"$name\" in the food catalogue yet. Try a specific dish such as idli, masala dosa, sambar or vegetable biryani. Nothing was saved.")
            }
        }

        // Schedule: add task / complete task / plan day
        val add = addTaskRegex.matchEntire(text)
        if (add != null) {
            var body = add.groupValues[1].trim()
            var dueAt: Long? = null
            val time = timeRegex.find(body)
            if (time != null) {
                val hourRaw = time.groupValues[1].toIntOrNull() ?: -1
                val minute = time.groupValues[2].toIntOrNull() ?: 0
                if (hourRaw in 0..23 && minute in 0..59) {
                    var hour = hourRaw
                    when (time.groupValues[3]) {
                        "pm" -> if (hour < 12) hour += 12
                        "am" -> if (hour == 12) hour = 0
                    }
                    var day = LocalDate.now(zone)
                    if (time.groupValues[4] == "tomorrow") day = day.plusDays(1)
                    dueAt = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
                    body = body.substring(0, time.range.first).trim()
                }
            }
            if (body.isNotEmpty()) {
                val priority = if (Regex("\\b(?:urgent|important|asap)\\b").containsMatchIn(text)) "high" else "normal"
                return LocalOutcome(ops = listOf(LocalOp.AddTask(body.take(160), dueAt, priority)))
            }
        }
        val done = doneRegex.matchEntire(text)
        if (done != null) {
            val query = clean(done.groupValues[1])
            if (query.length >= 2) return LocalOutcome(ops = listOf(LocalOp.CompleteTask(query)))
        }
        if (planRegex.containsMatchIn(text) || bare in setOf("plan my day", "my timetable", "daily plan", "suggest a timetable", "my schedule")) {
            return LocalOutcome(reply = planDay())
        }

        // Summary and other questions
        if (summaryRegex.containsMatchIn(text) || summaryRegex.containsMatchIn(bare)) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        if (Regex("\\b(?:how much|how many|how long)\\b").containsMatchIn(text) && listOf("water", "drank", "study", "studied", "learning", "sleep", "slept", "activity").any { it in text }) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        if (text.startsWith("remember")) {
            return LocalOutcome(reply = "I can remember that when you're signed in to your AURA server. Locally, you can add it as a task instead.")
        }
        if (text.startsWith("what did i") || text.startsWith("how am i")) {
            return LocalOutcome(reply = summaryText(metrics, text))
        }
        return LocalOutcome(reply = fallback)
    }

    private fun planDay(): String {
        return "Here is a suggested plan for today. It is a suggestion, not a fixed timetable:\n" +
            "7:00 AM — Wake up and hydrate if thirsty\n" +
            "8:00 AM — Breakfast\n" +
            "9:00 AM — Focused learning block (50 min study + 10 min break)\n" +
            "1:30 PM — Lunch and a short walk\n" +
            "4:00 PM — Project work block\n" +
            "7:30 PM — Dinner\n" +
            "10:00 PM — Wind down, screens off, sleep preparation\n" +
            "Tell me what to change, or add any of these as tasks."
    }

    private fun summaryText(metrics: DailyMetrics, text: String): String {
        val parts = mutableListOf<String>()
        parts += if (metrics.waterEntries > 0) "water ${metrics.waterMl.toInt()}/${metrics.effectiveWaterGoalMl.toInt()} ml" else "no water logged yet"
        if ("water" !in text || listOf("study", "sleep", "summary", "activity", "food", "eat").any { it in text }) {
            parts += if (metrics.foodEntries > 0) "food ${metrics.calories.toInt()} kcal" else "no food logged yet"
            parts += if (metrics.studyEntries > 0) "study ${metrics.studyMinutes} min" else "no study logged yet"
            parts += if (metrics.exerciseEntries > 0) "activity ${metrics.exerciseMinutes} min" else "no activity logged yet"
            parts += if (metrics.sleepEntries > 0) "sleep ${String.format(Locale.US, "%.1f", metrics.sleepMinutes / 60.0)} h" else "no sleep logged yet"
        }
        val head = "Summary for today: " + parts.joinToString(", ")
        return if (parts.size > 1) "$head. Balance score: ${metrics.scores.life}/100 based only on today's logs." else "$head."
    }

    fun describeOp(op: LocalOp, metricsBefore: DailyMetrics): String = when (op) {
        is LocalOp.Water -> "Logged ${op.amountMl.toInt()} ml of water."
        is LocalOp.Food -> "Logged ${op.quantity} × ${op.food.name} for ${op.mealType}: about ${(op.food.calories * op.quantity).toInt()} kcal. These values are estimates."
        is LocalOp.Study -> "Logged ${op.minutes} minutes of ${op.subject}" + (op.topic?.let { " — topic: $it." } ?: ".")
        is LocalOp.Exercise -> "Logged ${op.minutes} minutes of ${op.type.replace('_', ' ')} (${op.intensity} intensity)." + if (op.assumedDuration) " I assumed 30 minutes. Tell me the duration if it was different." else ""
        is LocalOp.Sleep -> "Logged ${String.format(Locale.US, "%.1f", op.minutes / 60.0)} hours of sleep" + (op.quality?.let { " with self-reported quality $it/5" } ?: "") + ". This is your record, not a medical assessment."
        is LocalOp.AddTask -> "Added task: \"${op.title}\"." + if (op.dueAt != null) " A reminder is scheduled." else ""
        is LocalOp.CompleteTask -> "Marked \"${op.query}\" as done."
    }
}
