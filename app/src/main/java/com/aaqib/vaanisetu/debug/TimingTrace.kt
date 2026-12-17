package com.aaqib.vaanisetu.debug

/**
 * Ek command ke har charan ka samay naapta hai:
 * bolna khatm -> final natija -> parse -> action -> screen badli.
 *
 * Maksad: andaze ke bajaye aankdon se pata chale ki asal deri kahan hai
 * (recognizer mein, parse mein, action mein, ya screen badalne mein).
 *
 * Pure Kotlin hai (nanoTime) taaki JVM unit test mein chal sake.
 * Har stage ka pehla mark hi rehta hai — duplicate segment result
 * purane samay ko overwrite nahi karta.
 */
class TimingTrace(
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {

    enum class Stage {
        SPEECH_END, FINAL_RESULT, PARSED, ACTION_START, ACTION_DONE, SCREEN_CHANGED
    }

    private val marks = HashMap<Stage, Long>()

    @Synchronized
    fun mark(stage: Stage) {
        if (!marks.containsKey(stage)) {
            marks[stage] = clockMs()
        }
    }

    @Synchronized
    fun has(stage: Stage): Boolean = marks.containsKey(stage)

    @Synchronized
    fun deltaMs(from: Stage, to: Stage): Long? {
        val a = marks[from] ?: return null
        val b = marks[to] ?: return null
        return b - a
    }

    /**
     * Ek line ka summary, jaise:
     * "eos>final=420ms final>parse=3ms parse>action=5ms action=120ms action>screen=300ms total=848ms"
     * Jo stage nahi mila, wahan "-" aata hai — jhootha number kabhi nahi.
     */
    @Synchronized
    fun summary(): String {
        fun seg(label: String, from: Stage, to: Stage): String {
            val d = deltaMs(from, to)
            return if (d == null) "$label=-" else "$label=${d}ms"
        }
        val total = deltaMs(Stage.SPEECH_END, Stage.SCREEN_CHANGED)
            ?: deltaMs(Stage.SPEECH_END, Stage.ACTION_DONE)
            ?: deltaMs(Stage.FINAL_RESULT, Stage.ACTION_DONE)
        return listOf(
            seg("eos>final", Stage.SPEECH_END, Stage.FINAL_RESULT),
            seg("final>parse", Stage.FINAL_RESULT, Stage.PARSED),
            seg("parse>action", Stage.PARSED, Stage.ACTION_START),
            seg("action", Stage.ACTION_START, Stage.ACTION_DONE),
            seg("action>screen", Stage.ACTION_DONE, Stage.SCREEN_CHANGED),
            if (total == null) "total=-" else "total=${total}ms"
        ).joinToString(" ")
    }
}
