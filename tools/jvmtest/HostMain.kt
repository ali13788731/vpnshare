import ir.mrpc.hotshare.host.*

/** Runs the real Android host engine on a desktop JVM for the Windows client's integration tests. */
fun main(a: Array<String>) {
    val code = a.getOrElse(0) { "12345678" }
    val disc = a.getOrElse(1) { "47474" }.toInt()
    val port = 20000 + (code.take(4).toInt() % 20000)
    val approveAll = a.getOrElse(2) { "open" } == "open"
    val s = Socks5Server(code, port, ServerConfig(blockLocal = false, allowPrivate = true),
        approve = if (approveAll) null else ({ _, _, _ -> false }))
    s.start()
    DiscoveryResponder({ port }, { "Test Phone" }, disc).start()
    println("READY $port")
    while (true) Thread.sleep(1000)
}
