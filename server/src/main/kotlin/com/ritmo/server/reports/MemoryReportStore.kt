package com.ritmo.server.reports

import com.ritmo.server.BBox
import java.util.concurrent.ConcurrentHashMap

/** Keeps everything in memory: for tests and for running the server without a database. */
class MemoryReportStore : ReportStore {
    private val reports = ConcurrentHashMap<String, StoredReport>()
    private val votes = ConcurrentHashMap.newKeySet<Pair<String, String>>()
    private val trust = ConcurrentHashMap<String, Int>()
    private val cameras = ConcurrentHashMap<String, List<SpeedCamera>>()

    override fun insert(report: StoredReport) {
        reports[report.id] = report
    }

    override fun get(id: String) = reports[id]

    override fun update(report: StoredReport) {
        reports[report.id] = report
    }

    override fun delete(id: String) {
        reports.remove(id)
        votes.removeIf { it.first == id }
    }

    override fun active(box: BBox, now: Long) = reports.values.filter { it.expiresAt > now && it.position in box }

    override fun all(limit: Int) = reports.values.sortedByDescending { it.createdAt }.take(limit)

    override fun purge(now: Long, graceMillis: Long): Int {
        val old = reports.values.filter { it.expiresAt < now - graceMillis }
        old.forEach { delete(it.id) }
        return old.size
    }

    override fun countByDeviceSince(deviceKey: String, since: Long) =
        reports.values.count { it.deviceKey == deviceKey && it.createdAt >= since }

    override fun vote(reportId: String, deviceKey: String) = votes.add(reportId to deviceKey)

    override fun trust(deviceKey: String) = trust[deviceKey] ?: 0

    override fun adjustTrust(deviceKey: String, delta: Int) {
        trust.merge(deviceKey, delta, Int::plus)
    }

    override fun replaceCameras(source: String, cameras: List<SpeedCamera>) {
        this.cameras[source] = cameras
    }

    override fun cameras(box: BBox) = cameras.values.flatten().filter { it.position in box }
}
