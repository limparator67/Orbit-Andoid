package game.orbit

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.*
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

// A single peer, newline framed UTF-8. Blocking accept, connect, reads and writes stay off the UI thread.
@SuppressLint("MissingPermission")
class RadioLink(private val context: Context, private val emit: (Int, String) -> Unit) {
    private val service = UUID.fromString("5bcbb8c3-ab43-4dc7-91af-417900000001")
    private val port = 4179
    private var active: Session? = null
    private fun adapter() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
        ?.adapter?.takeIf { it.isEnabled } ?: throw IllegalStateException("Enable Classic Bluetooth first")

    fun error(serial: Int, message: String) {
        emit(serial, JSONObject().put("event","error").put("message",message).toString())
    }

    fun command(cmd: String, args: JSONObject) {
        val serial = args.optInt("serial")
        when (cmd) {
            "LIST_PAIRED_DEVICES" -> thread {
                try {
                    val list = JSONArray()
                    adapter().bondedDevices.forEach {
                        list.put(JSONObject().put("name", it.name ?: "Device").put("address", it.address))
                    }
                    emit(0, JSONObject().put("devices", list).put("message",
                        if (list.length() == 0) "Pair in Android settings first" else "Choose a device").toString())
                } catch (_: Exception) { error(0, "Check Bluetooth and Nearby devices permission") }
            }
            "HOST", "CONNECT_BT", "CONNECT_LAN" -> {
                close()
                val s = Session(serial)
                active = s
                thread { s.open(cmd, args) }
            }
            "SEND_PACKET" -> active?.takeIf { it.serial == serial }?.send(args.optString("raw"))
            "CLOSE" -> if (active?.serial == serial) close()
        }
    }
    fun close() { active?.stop(); active = null }

    private inner class Session(val serial: Int) {
        private val resources = mutableListOf<Closeable>()
        private val outgoing = ArrayBlockingQueue<String>(128)
        @Volatile private var stopped = false
        @Synchronized private fun <T: Closeable> track(item: T): T {
            if (stopped) { item.close(); throw IOException() }
            resources.add(item)
            return item
        }
        @Synchronized fun stop(reason: String? = null) {
            if (stopped) return
            stopped = true
            outgoing.clear()
            outgoing.offer("")
            val items = resources.toList()
            thread { items.forEach { runCatching { it.close() } } }
            if (reason != null) error(serial, reason)
        }
        fun send(raw: String) {
            if (!stopped && raw.length in 1..32768 && !raw.contains('\n') && !outgoing.offer(raw))
                stop("Link stalled · Rejoin from CO-OP")
        }
        private fun waiting(address: String) {
            emit(serial, JSONObject().put("event","waiting").put("address",address).toString())
        }
        fun open(cmd: String, args: JSONObject) {
            try {
                val room = args.getString("room")
                require(room.matches(Regex("[A-Z0-9]{3,6}")))
                val host = cmd == "HOST"
                val address = args.optString("address")
                if (args.optString("mode") == "BT") {
                    val bt = adapter()
                    val socket = if (host) {
                        val listener = track(bt.listenUsingRfcommWithServiceRecord("ORBIT", service))
                        waiting("Bluetooth")
                        val peer = track(listener.accept())
                        listener.close()
                        peer
                    } else {
                        val device = bt.bondedDevices.first { it.address == address }
                        track(device.createRfcommSocketToServiceRecord(service)).also { it.connect() }
                    }
                    pump(socket.inputStream, socket.outputStream, room, host)
                } else {
                    val socket = if (host) {
                        val server = track(ServerSocket())
                        server.reuseAddress = true
                        server.bind(InetSocketAddress(port), 1)
                        val addresses = NetworkInterface.getNetworkInterfaces().toList()
                            .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                            .filter { it.isSiteLocalAddress }.joinToString(" / ") { it.hostAddress ?: "" }
                        waiting(addresses.ifEmpty { "Check Wi-Fi IP in Settings" })
                        val peer = track(server.accept())
                        server.close()
                        peer
                    } else {
                        require(address.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")))
                        val ip = InetAddress.getByName(address)
                        require(ip is Inet4Address && (ip.isSiteLocalAddress || ip.isLinkLocalAddress))
                        track(Socket()).also { it.connect(InetSocketAddress(ip, port), 8000) }
                    }
                    socket.tcpNoDelay = true
                    socket.soTimeout = 20000
                    pump(socket.getInputStream(), socket.getOutputStream(), room, host)
                }
            } catch (_: Exception) { stop("Link closed · Check room, host and permissions, then rejoin") }
        }
        private fun pump(input: InputStream, output: OutputStream, room: String, host: Boolean) {
            val reader = input.bufferedReader(Charsets.UTF_8)
            val writer = output.bufferedWriter(Charsets.UTF_8)
            fun line(): String {
                val buf = StringBuilder()
                while (buf.length <= 32768) {
                    val ch = reader.read()
                    if (ch == -1) throw EOFException()
                    if (ch == 10) return buf.toString()
                    buf.append(ch.toChar())
                }
                throw IOException("Frame too large")
            }
            fun put(value: String) { writer.write(value); writer.write("\n"); writer.flush() }
            if (host) {
                require(line() == "ORBIT/1 $room")
                put("READY")
            } else {
                put("ORBIT/1 $room")
                require(line() == "READY")
            }
            thread {
                try {
                    while (!stopped) {
                        val raw = outgoing.take()
                        if (raw.isEmpty()) break
                        put(raw)
                    }
                } catch (_: Exception) { stop("Peer disconnected") }
            }
            emit(serial, """{"event":"connected"}""")
            while (!stopped) {
                val raw = line()
                val packet = JSONObject(raw)
                if (packet.optString("room") == room && !packet.has("event")) emit(serial, raw)
            }
        }
    }
}
