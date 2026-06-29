package com.example.services

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TransitStation(
    val id: String,
    val name: String,
    val lineCode: String, // "Blue", "Yellow", "Red", "Aqua", "Central", "Western"
    val lineName: String, // e.g. "Line 1 (Blue)", "Central Line"
    val stationCode: String, // e.g. "MM-4", "CR-K"
    val isInterchange: Boolean = false,
    val interchangeLines: List<String> = emptyList()
)

data class RouteSegment(
    val station: TransitStation,
    val isInterchangeNode: Boolean = false,
    val isCurrentHighlight: Boolean = false,
    val notes: String? = null
)

data class TransitRouteResult(
    val origin: TransitStation,
    val destination: TransitStation,
    val path: List<RouteSegment>,
    val totalStations: Int,
    val totalInterchanges: Int,
    val estimatedFare: Int,
    val estimatedTimeMinutes: Int,
    val tips: List<String>
)

class MetroRouteService private constructor() {

    // Unique static list of stations
    val stations: List<TransitStation> = listOf(
        // ==================== LINE 1 (BLUE) ====================
        TransitStation("L1_01", "Versova", "Blue", "Line 1 (Blue)", "MM-1"),
        TransitStation("L1_02", "D.N. Nagar", "Blue", "Line 1 (Blue)", "MM-2", true, listOf("Line 2A (Yellow)")),
        TransitStation("L1_03", "Azad Nagar", "Blue", "Line 1 (Blue)", "MM-3"),
        TransitStation("L1_04", "Andheri", "Blue", "Line 1 (Blue)", "MM-4", true, listOf("Western Line")),
        TransitStation("L1_05", "Western Express Highway", "Blue", "Line 1 (Blue)", "MM-5", true, listOf("Line 7 (Red)")),
        TransitStation("L1_06", "Chakala (JB Nagar)", "Blue", "Line 1 (Blue)", "MM-6"),
        TransitStation("L1_07", "Airport Road", "Blue", "Line 1 (Blue)", "MM-7"),
        TransitStation("L1_08", "Marol Naka", "Blue", "Line 1 (Blue)", "MM-8", true, listOf("Line 3 (Aqua)")),
        TransitStation("L1_09", "Saki Naka", "Blue", "Line 1 (Blue)", "MM-9"),
        TransitStation("L1_10", "Asalpha", "Blue", "Line 1 (Blue)", "MM-10"),
        TransitStation("L1_11", "Jagruti Nagar", "Blue", "Line 1 (Blue)", "MM-11"),
        TransitStation("L1_12", "Ghatkopar", "Blue", "Line 1 (Blue)", "MM-12", true, listOf("Central Line")),

        // ==================== LINE 2A (YELLOW) ====================
        TransitStation("L2A_01", "Dahisar East", "Yellow", "Line 2A (Yellow)", "YE-1", true, listOf("Line 7 (Red)")),
        TransitStation("L2A_02", "Anand Nagar", "Yellow", "Line 2A (Yellow)", "YE-2"),
        TransitStation("L2A_03", "Kandarpada", "Yellow", "Line 2A (Yellow)", "YE-3"),
        TransitStation("L2A_04", "Mandapeshwar", "Yellow", "Line 2A (Yellow)", "YE-4"),
        TransitStation("L2A_05", "IC Colony", "Yellow", "Line 2A (Yellow)", "YE-5"),
        TransitStation("L2A_06", "Eksar", "Yellow", "Line 2A (Yellow)", "YE-6"),
        TransitStation("L2A_07", "Borivali West", "Yellow", "Line 2A (Yellow)", "YE-7"),
        TransitStation("L2A_08", "Shimpoli", "Yellow", "Line 2A (Yellow)", "YE-8"),
        TransitStation("L2A_09", "Kandivali West", "Yellow", "Line 2A (Yellow)", "YE-9"),
        TransitStation("L2A_10", "Dahanukarwadi", "Yellow", "Line 2A (Yellow)", "YE-10"),
        TransitStation("L2A_11", "Valnai", "Yellow", "Line 2A (Yellow)", "YE-11"),
        TransitStation("L2A_12", "Mith Chowky", "Yellow", "Line 2A (Yellow)", "YE-12"),
        TransitStation("L2A_13", "Charkop", "Yellow", "Line 2A (Yellow)", "YE-13"),
        TransitStation("L2A_14", "Kamraj Nagar", "Yellow", "Line 2A (Yellow)", "YE-14"),
        TransitStation("L2A_15", "Bangur Nagar", "Yellow", "Line 2A (Yellow)", "YE-15"),
        TransitStation("L2A_16", "Goregaon West", "Yellow", "Line 2A (Yellow)", "YE-16"),
        TransitStation("L2A_17", "Oshiwara", "Yellow", "Line 2A (Yellow)", "YE-17"),
        TransitStation("L2A_18", "Lower Oshiwara", "Yellow", "Line 2A (Yellow)", "YE-18"),
        TransitStation("L2A_19", "Andheri West", "Yellow", "Line 2A (Yellow)", "YE-19", true, listOf("Line 1 (Blue)")),

        // ==================== LINE 7 (RED) ====================
        TransitStation("L7_01", "Dahisar East (L7)", "Red", "Line 7 (Red)", "RD-1", true, listOf("Line 2A (Yellow)")),
        TransitStation("L7_02", "Ovaripada", "Red", "Line 7 (Red)", "RD-2"),
        TransitStation("L7_03", "National Park", "Red", "Line 7 (Red)", "RD-3"),
        TransitStation("L7_04", "Devipada", "Red", "Line 7 (Red)", "RD-4"),
        TransitStation("L7_05", "Magathane", "Red", "Line 7 (Red)", "RD-5"),
        TransitStation("L7_06", "Poinsar", "Red", "Line 7 (Red)", "RD-6"),
        TransitStation("L7_07", "Akurli", "Red", "Line 7 (Red)", "RD-7"),
        TransitStation("L7_08", "Kurar", "Red", "Line 7 (Red)", "RD-8"),
        TransitStation("L7_09", "Dindoshi", "Red", "Line 7 (Red)", "RD-9"),
        TransitStation("L7_10", "Aarey", "Red", "Line 7 (Red)", "RD-10", true, listOf("Line 3 (Aqua)")),
        TransitStation("L7_11", "Mahanand", "Red", "Line 7 (Red)", "RD-11"),
        TransitStation("L7_12", "Jogeshwari East", "Red", "Line 7 (Red)", "RD-12"),
        TransitStation("L7_13", "Shankarwadi", "Red", "Line 7 (Red)", "RD-13"),
        TransitStation("L7_14", "Gundavali", "Red", "Line 7 (Red)", "RD-14", true, listOf("Line 1 (Blue)")),

        // ==================== LINE 3 (AQUA) ====================
        TransitStation("L3_01", "Aarey Colony", "Aqua", "Line 3 (Aqua)", "AQ-1", true, listOf("Line 7 (Red)")),
        TransitStation("L3_02", "SEEPZ", "Aqua", "Line 3 (Aqua)", "AQ-2"),
        TransitStation("L3_03", "MIDC", "Aqua", "Line 3 (Aqua)", "AQ-3"),
        TransitStation("L3_04", "Marol Naka (L3)", "Aqua", "Line 3 (Aqua)", "AQ-4", true, listOf("Line 1 (Blue)")),
        TransitStation("L3_05", "CSMIA T2 (Airport T2)", "Aqua", "Line 3 (Aqua)", "AQ-5"),
        TransitStation("L3_06", "Sahar Road", "Aqua", "Line 3 (Aqua)", "AQ-6"),
        TransitStation("L3_07", "CSMIA T1 (Airport T1)", "Aqua", "Line 3 (Aqua)", "AQ-7"),
        TransitStation("L3_08", "Santacruz Metro", "Aqua", "Line 3 (Aqua)", "AQ-8"),
        TransitStation("L3_09", "Bandra Kurla Complex", "Aqua", "Line 3 (Aqua)", "AQ-9"),
        TransitStation("L3_10", "Dharavi", "Aqua", "Line 3 (Aqua)", "AQ-10"),
        TransitStation("L3_11", "Shitaladevi", "Aqua", "Line 3 (Aqua)", "AQ-11"),
        TransitStation("L3_12", "Dadar Metro", "Aqua", "Line 3 (Aqua)", "AQ-12", true, listOf("Central Line", "Western Line")),
        TransitStation("L3_13", "Siddhivinayak", "Aqua", "Line 3 (Aqua)", "AQ-13"),
        TransitStation("L3_14", "Worli", "Aqua", "Line 3 (Aqua)", "AQ-14"),
        TransitStation("L3_15", "Mumbai Central Metro", "Aqua", "Line 3 (Aqua)", "AQ-15", true, listOf("Western Line")),
        TransitStation("L3_16", "Kalbadevi", "Aqua", "Line 3 (Aqua)", "AQ-16"),
        TransitStation("L3_17", "CST Metro", "Aqua", "Line 3 (Aqua)", "AQ-17", true, listOf("Central Line")),
        TransitStation("L3_18", "Churchgate Metro", "Aqua", "Line 3 (Aqua)", "AQ-18", true, listOf("Western Line")),
        TransitStation("L3_19", "Cuffe Parade", "Aqua", "Line 3 (Aqua)", "AQ-19"),

        // ==================== CENTRAL SUBURBAN RAIL ====================
        TransitStation("CR_01", "Kurla", "Central", "Central Line", "CR-K", true, listOf("Western Line", "Line 1 (Blue)")),
        TransitStation("CR_02", "Ghatkopar (CR)", "Central", "Central Line", "CR-G", true, listOf("Line 1 (Blue)")),
        TransitStation("CR_03", "Dadar (CR)", "Central", "Central Line", "CR-D", true, listOf("Western Line", "Line 3 (Aqua)")),
        TransitStation("CR_04", "CSMT", "Central", "Central Line", "CR-C", true, listOf("Line 3 (Aqua)")),

        // ==================== WESTERN SUBURBAN RAIL ====================
        TransitStation("WR_01", "Churchgate", "Western", "Western Line", "WR-C", true, listOf("Line 3 (Aqua)")),
        TransitStation("WR_02", "Dadar (WR)", "Western", "Western Line", "WR-D", true, listOf("Central Line", "Line 3 (Aqua)")),
        TransitStation("WR_03", "Bandra", "Western", "Western Line", "WR-B"),
        TransitStation("WR_04", "Andheri (WR)", "Western", "Western Line", "WR-A", true, listOf("Line 1 (Blue)")),
        TransitStation("WR_05", "Borivali", "Western", "Western Line", "WR-BO")
    )

    private val adjacencyList: Map<String, List<String>>

    init {
        val adj = mutableMapOf<String, MutableList<String>>()

        fun addEdge(u: String, v: String) {
            adj.getOrPut(u) { mutableListOf() }.add(v)
            adj.getOrPut(v) { mutableListOf() }.add(u)
        }

        // --- Line 1 Adjacencies ---
        val line1 = listOf("L1_01", "L1_02", "L1_03", "L1_04", "L1_05", "L1_06", "L1_07", "L1_08", "L1_09", "L1_10", "L1_11", "L1_12")
        for (i in 0 until line1.size - 1) {
            addEdge(line1[i], line1[i + 1])
        }

        // --- Line 2A Adjacencies ---
        val line2a = listOf(
            "L2A_01", "L2A_02", "L2A_03", "L2A_04", "L2A_05", "L2A_06", "L2A_07", "L2A_08", "L2A_09",
            "L2A_10", "L2A_11", "L2A_12", "L2A_13", "L2A_14", "L2A_15", "L2A_16", "L2A_17", "L2A_18", "L2A_19"
        )
        for (i in 0 until line2a.size - 1) {
            addEdge(line2a[i], line2a[i + 1])
        }

        // --- Line 7 Adjacencies ---
        val line7 = listOf(
            "L7_01", "L7_02", "L7_03", "L7_04", "L7_05", "L7_06", "L7_07", "L7_08", "L7_09",
            "L7_10", "L7_11", "L7_12", "L7_13", "L7_14"
        )
        for (i in 0 until line7.size - 1) {
            addEdge(line7[i], line7[i + 1])
        }

        // --- Line 3 Adjacencies ---
        val line3 = listOf(
            "L3_01", "L3_02", "L3_03", "L3_04", "L3_05", "L3_06", "L3_07", "L3_08", "L3_09",
            "L3_10", "L3_11", "L3_12", "L3_13", "L3_14", "L3_15", "L3_16", "L3_17", "L3_18", "L3_19"
        )
        for (i in 0 until line3.size - 1) {
            addEdge(line3[i], line3[i + 1])
        }

        // --- Central Suburban Rail Adjacencies ---
        val central = listOf("CR_04", "CR_03", "CR_01", "CR_02") // CSMT -> Dadar -> Kurla -> Ghatkopar
        for (i in 0 until central.size - 1) {
            addEdge(central[i], central[i + 1])
        }

        // --- Western Suburban Rail Adjacencies ---
        val western = listOf("WR_01", "WR_02", "WR_03", "WR_04", "WR_05") // Churchgate -> Dadar -> Bandra -> Andheri -> Borivali
        for (i in 0 until western.size - 1) {
            addEdge(western[i], western[i + 1])
        }

        // --- Cross-Line Interchanges (Transfer Edges) ---
        // 1. D.N. Nagar (L1) <-> Andheri West (L2A)
        addEdge("L1_02", "L2A_19")
        
        // 2. Dahisar East (L2A) <-> Dahisar East (L7)
        addEdge("L2A_01", "L7_01")
        
        // 3. WEH (L1) <-> Gundavali (L7) (Direct Skywalk)
        addEdge("L1_05", "L7_14")
        
        // 4. Marol Naka (L1) <-> Marol Naka L3 (L3)
        addEdge("L1_08", "L3_04")
        
        // 5. Aarey (L7) <-> Aarey Colony (L3)
        addEdge("L7_10", "L3_01")

        // 6. Local Rail transfers to Metro
        addEdge("CR_02", "L1_12") // Ghatkopar CR <-> Ghatkopar Metro Line 1
        addEdge("WR_04", "L1_04") // Andheri WR <-> Andheri Metro Line 1
        addEdge("CR_03", "WR_02") // Dadar CR <-> Dadar WR
        addEdge("CR_03", "L3_12") // Dadar CR <-> Dadar Metro Line 3
        addEdge("WR_02", "L3_12") // Dadar WR <-> Dadar Metro Line 3
        addEdge("CR_04", "L3_17") // CSMT CR <-> CST Metro Line 3
        addEdge("WR_01", "L3_18") // Churchgate WR <-> Churchgate Metro Line 3

        adjacencyList = adj
    }

    /**
     * Search Transit routes between origin name/code and destination name/code.
     */
    suspend fun findRoute(originQuery: String, destQuery: String): TransitRouteResult? = withContext(Dispatchers.IO) {
        val oStation = findStationByQuery(originQuery) ?: return@withContext null
        val dStation = findStationByQuery(destQuery) ?: return@withContext null

        if (oStation.id == dStation.id) {
            return@withContext TransitRouteResult(
                origin = oStation,
                destination = dStation,
                path = listOf(RouteSegment(oStation, isCurrentHighlight = true)),
                totalStations = 1,
                totalInterchanges = 0,
                estimatedFare = 10,
                estimatedTimeMinutes = 0,
                tips = listOf("You are already at your destination!")
            )
        }

        // BFS Path Finding
        val queue = ArrayDeque<List<String>>()
        val visited = mutableSetOf<String>()

        queue.add(listOf(oStation.id))
        visited.add(oStation.id)

        var shortestPathIds: List<String>? = null

        while (queue.isNotEmpty()) {
            val currentPath = queue.removeFirst()
            val lastNodeId = currentPath.last()

            if (lastNodeId == dStation.id) {
                shortestPathIds = currentPath
                break
            }

            val neighbors = adjacencyList[lastNodeId] ?: emptyList()
            for (neighbor in neighbors) {
                if (neighbor !in visited) {
                    visited.add(neighbor)
                    val newPath = currentPath.toMutableList().apply { add(neighbor) }
                    queue.add(newPath)
                }
            }
        }

        if (shortestPathIds == null) return@withContext null

        // Convert path IDs into TransitStations and identify interchanges
        val rawPathStations = shortestPathIds.map { id -> stations.first { it.id == id } }
        val pathSegments = mutableListOf<RouteSegment>()
        
        var interchangesCount = 0
        var currentLine = rawPathStations.first().lineCode

        for (i in rawPathStations.indices) {
            val currentSt = rawPathStations[i]
            
            // Check if there's a line change or direct transition
            val isInterchange = if (i > 0) {
                val prevSt = rawPathStations[i - 1]
                if (prevSt.lineCode != currentSt.lineCode) {
                    interchangesCount++
                    currentLine = currentSt.lineCode
                    true
                } else false
            } else false

            val noteText = if (isInterchange) {
                "Transfer to ${currentSt.lineName}"
            } else if (i == 0) {
                "Board train on ${currentSt.lineName}"
            } else if (i == rawPathStations.size - 1) {
                "De-board train"
            } else null

            pathSegments.add(
                RouteSegment(
                    station = currentSt,
                    isInterchangeNode = isInterchange || currentSt.isInterchange,
                    isCurrentHighlight = (i == 0 || i == rawPathStations.size - 1),
                    notes = noteText
                )
            )
        }

        // Calculate travel metrics
        val stationCount = rawPathStations.size
        val minutesPerStation = 2
        val minutesPerInterchange = 6
        val estimatedTime = (stationCount - 1) * minutesPerStation + interchangesCount * minutesPerInterchange
        
        // Base fare 10, +5 per station, capped at 60
        val baseFare = 10
        val estimatedFare = minOf(60, baseFare + (stationCount - 1) * 4)

        // Generate personalized journey tips based on origin/destination/lines
        val platformNumber = if (oStation.lineCode == "Blue") "Platform 1" else "Platform 2"
        val gateName = if (dStation.lineCode == "Aqua") "Exit Gate 3 (A/B)" else "Exit Gate A"
        val tipsList = mutableListOf(
            "Board from $platformNumber at ${oStation.name}.",
            "Exit at $gateName at ${dStation.name} for the fastest exit route.",
            "Carry a Mumbai Metro One Card or pay via QR Code on the app to bypass ticket queues."
        )

        if (interchangesCount > 0) {
            tipsList.add(1, "Look for the colored floor arrows at interchange stations for easy transfers.")
        }

        if (rawPathStations.any { it.lineCode == "Central" || it.lineCode == "Western" }) {
            tipsList.add("Local Train components require active ATVM tickets or UTS app bookings.")
        }

        TransitRouteResult(
            origin = oStation,
            destination = dStation,
            path = pathSegments,
            totalStations = stationCount,
            totalInterchanges = interchangesCount,
            estimatedFare = estimatedFare,
            estimatedTimeMinutes = estimatedTime,
            tips = tipsList
        )
    }

    private fun findStationByQuery(query: String): TransitStation? {
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return null

        // Exact match by Code
        stations.firstOrNull { it.stationCode.lowercase() == clean }?.let { return it }
        // Exact match by Name
        stations.firstOrNull { it.name.lowercase() == clean }?.let { return it }
        // Contains match by Name
        stations.firstOrNull { it.name.lowercase().contains(clean) }?.let { return it }

        return null
    }

    companion object {
        private var instance: MetroRouteService? = null

        fun getInstance(): MetroRouteService {
            return synchronized(this) {
                instance ?: MetroRouteService().also { instance = it }
            }
        }
    }
}
