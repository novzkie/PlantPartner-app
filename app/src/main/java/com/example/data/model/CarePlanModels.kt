package com.example.data.model

data class CarePlanTask(
    val text: String,
    val isChecked: Boolean = false
)

data class CarePlanDay(
    val day: Int,
    val title: String,
    val tasks: List<CarePlanTask>
)

enum class ChatRole {
    USER,
    MODEL
}

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String
)

/**
 * Pure-Kotlin JSON codec for 7-day care plans so serialization and parsing work
 * identically on Android devices and in local JVM unit tests.
 */
object CarePlanCodec {

    fun encode(days: List<CarePlanDay>): String {
        val sb = StringBuilder()
        sb.append("{\"days\":[")
        days.forEachIndexed { dayIdx, day ->
            if (dayIdx > 0) sb.append(',')
            sb.append("{\"day\":").append(day.day)
            sb.append(",\"title\":\"").append(escapeJson(day.title)).append('"')
            sb.append(",\"tasks\":[")
            day.tasks.forEachIndexed { taskIdx, task ->
                if (taskIdx > 0) sb.append(',')
                sb.append("{\"text\":\"").append(escapeJson(task.text)).append('"')
                sb.append(",\"isChecked\":").append(task.isChecked).append('}')
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decodeSavedPlan(json: String): List<CarePlanDay> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = SimpleJsonParser(json).parseValue() as? Map<*, *> ?: return emptyList()
            val rawDays = root["days"] as? List<*> ?: return emptyList()
            rawDays.mapIndexedNotNull { index, item ->
                val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
                val dayNum = (obj["day"] as? Number)?.toInt() ?: (index + 1)
                val title = (obj["title"] as? String)?.trim().orEmpty()
                val rawTasks = obj["tasks"] as? List<*> ?: emptyList<Any>()
                val tasks = rawTasks.mapNotNull { taskItem ->
                    when (taskItem) {
                        is Map<*, *> -> {
                            val text = (taskItem["text"] as? String)?.trim().orEmpty()
                            if (text.isBlank()) null
                            else CarePlanTask(
                                text = text,
                                isChecked = (taskItem["isChecked"] as? Boolean) ?: false
                            )
                        }
                        is String -> {
                            val text = taskItem.trim()
                            if (text.isBlank()) null else CarePlanTask(text = text)
                        }
                        else -> null
                    }
                }
                if (title.isBlank() && tasks.isEmpty()) {
                    null
                } else {
                    CarePlanDay(
                        day = dayNum.coerceIn(1, 7),
                        title = title.ifBlank { "Day $dayNum" },
                        tasks = tasks.take(2)
                    )
                }
            }.sortedBy { it.day }.take(7)
        }.getOrDefault(emptyList())
    }

    fun decodeGeminiPlanResponse(json: String): List<CarePlanDay> {
        if (json.isBlank()) return emptyList()
        val parsed = SimpleJsonParser(json).parseValue()
        val rawDays: List<*> = when (parsed) {
            is Map<*, *> -> parsed["days"] as? List<*> ?: emptyList<Any>()
            is List<*> -> parsed
            else -> emptyList<Any>()
        }

        val days = rawDays.mapIndexedNotNull { index, item ->
            val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val dayNum = ((obj["day"] as? Number)?.toInt() ?: (index + 1)).coerceIn(1, 7)
            val title = (obj["title"] as? String)?.trim().orEmpty()
            val rawTasks = obj["tasks"] as? List<*> ?: emptyList<Any>()
            val tasks = rawTasks.mapNotNull { taskItem ->
                val text = when (taskItem) {
                    is String -> taskItem.trim()
                    is Map<*, *> -> (taskItem["text"] as? String)?.trim().orEmpty()
                    else -> ""
                }
                if (text.isBlank()) null else CarePlanTask(text = text, isChecked = false)
            }.take(2)

            if (title.isBlank() || tasks.isEmpty()) {
                null
            } else {
                CarePlanDay(day = dayNum, title = title, tasks = tasks)
            }
        }.sortedBy { it.day }.take(7)

        return days
    }

    fun toggleTask(
        days: List<CarePlanDay>,
        dayIndex: Int,
        taskIndex: Int
    ): List<CarePlanDay> {
        if (dayIndex !in days.indices) return days
        return days.mapIndexed { dIdx, day ->
            if (dIdx != dayIndex || taskIndex !in day.tasks.indices) {
                day
            } else {
                day.copy(
                    tasks = day.tasks.mapIndexed { tIdx, task ->
                        if (tIdx == taskIndex) task.copy(isChecked = !task.isChecked) else task
                    }
                )
            }
        }
    }

    private fun escapeJson(value: String): String {
        val out = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') {
                    out.append(String.format("\\u%04x", ch.code))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }

    private class SimpleJsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) return null
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected JSON char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek('}')) {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (peek(',')) {
                    pos++
                } else {
                    expect('}')
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek(']')) {
                pos++
                return list
            }
            while (pos < input.length) {
                list.add(parseValue())
                skipWhitespace()
                if (peek(',')) {
                    pos++
                } else {
                    expect(']')
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Bad unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek('-')) pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val raw = input.substring(start, pos)
            return if (isFloat) raw.toDouble() else raw.toLong()
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(expected: Char): Boolean = pos < input.length && input[pos] == expected

        private fun expect(expected: Char) {
            if (pos >= input.length || input[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos++
        }
    }
}
