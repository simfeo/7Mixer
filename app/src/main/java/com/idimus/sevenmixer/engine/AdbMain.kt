package com.idimus.sevenmixer.engine

/**
 * The engine without Shizuku, started from a computer:
 *
 *   adb shell 'CLASSPATH=$(pm path com.idimus.sevenmixer | cut -d: -f2) app_process /system/bin \
 *       com.idimus.sevenmixer.engine.AdbMainKt list'
 *   ... AdbMainKt run nav=1 uid:10123=0.25 [seconds]
 *
 * Used for testing; the app itself talks to the Shizuku service.
 */
fun main(args: Array<String>) {
    val engine = Engine()
    when (args.firstOrNull()) {
        "list" -> println(engine.players().ifEmpty { "(no players)" })
        "run" -> {
            val pairs = args.drop(1).filter { '=' in it }.map { it.substringBefore('=') to it.substringAfter('=').toFloat() }
            val seconds = args.drop(1).firstOrNull { '=' !in it }?.toLong() ?: 30L
            engine.setLevels(pairs.map { it.first }.toTypedArray(), pairs.map { it.second }.toFloatArray())
            engine.start()
            repeat(seconds.toInt()) {
                Thread.sleep(1000)
                println("t=${it + 1}s ${engine.status()}")
                println(engine.players())
                System.out.flush()
            }
            engine.stop()
        }
        else -> println("usage: list | run key=gain ... [seconds]")
    }
}
