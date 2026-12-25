package id.voca.audio.core.data

import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.local.EffectProjectEntity
import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.local.ProjectGroupEntity
import id.voca.audio.core.data.local.ProjectWithAsset
import id.voca.audio.core.data.local.UserPresetEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.yield

/** DAO di memori untuk tes JVM. Fungsi gabungan (`@Transaction`) memakai implementasi asli dari [LibraryDao]. */
class FakeLibraryDao : LibraryDao {
    val assets = linkedMapOf<Long, AudioAssetEntity>()
    val groups = linkedMapOf<Long, ProjectGroupEntity>()
    val projects = linkedMapOf<Long, EffectProjectEntity>()
    val pending = linkedSetOf<String>()
    val protectedPending = linkedSetOf<String>()
    private var nextAsset = 1L
    private var nextGroup = 1L
    private var nextProject = 1L

    /** Dipanggil saat daftar berkas audio dibaca, untuk meniru kejadian di tengah pemulihan. */
    var onListAssets: () -> Unit = {}
    /** Nama berkas yang gagal dicatat, meniru penyimpanan penuh. */
    var failingFileName: String? = null
    var afterInsertProject: suspend () -> Unit = {}

    private val changes = MutableStateFlow(0)
    private val groupChanges = MutableStateFlow(0)
    private val presets = MutableStateFlow<Map<String, UserPresetEntity>>(emptyMap())

    private fun withAsset(p: EffectProjectEntity) = ProjectWithAsset(p, assets.getValue(p.assetId))

    /** Urutannya sama dengan query asli: yang terakhir diubah lebih dulu. */
    override fun observeAll(): Flow<List<ProjectWithAsset>> = changes.map {
        projects.values.sortedWith(compareByDescending<EffectProjectEntity> { it.updatedAt }.thenByDescending { it.id })
            .map(::withAsset)
    }

    override suspend fun get(id: Long): ProjectWithAsset? = projects[id]?.let(::withAsset)

    override suspend fun insert(project: EffectProjectEntity): Long {
        val id = nextProject++
        projects[id] = project.copy(id = id)
        changes.value++
        afterInsertProject()
        return id
    }

    override suspend fun insertAsset(asset: AudioAssetEntity): Long {
        check(asset.fileName != failingFileName) { "database or disk is full" }
        check(assets.values.none { it.fileName == asset.fileName }) { "UNIQUE constraint failed: ${asset.fileName}" }
        val id = nextAsset++
        assets[id] = asset.copy(id = id)
        return id
    }

    override suspend fun rename(id: Long, title: String, updatedAt: Long) {
        val project = projects[id] ?: return
        projects[id] = project.copy(title = title, updatedAt = updatedAt)
        changes.value++
    }

    override suspend fun setLegacyEffect(id: Long, presetId: String, nrEnabled: Boolean, updatedAt: Long) {
        if (projects[id]?.document != null) return
        val current = projects[id] ?: return
        saveDocument(id, current.revision, presetId, nrEnabled, current.nrModel, null, updatedAt)
    }

    override suspend fun saveDocument(
        id: Long,
        expectedRevision: Long,
        presetId: String,
        nrEnabled: Boolean,
        nrModel: String?,
        document: String?,
        updatedAt: Long,
    ): Int {
        val current = projects[id] ?: return 0
        if (current.revision != expectedRevision) return 0
        projects[id] = current.copy(
            presetId = presetId,
            nrEnabled = nrEnabled,
            nrModel = nrModel,
            document = document,
            updatedAt = updatedAt,
            revision = current.revision + 1L,
        )
        changes.value++
        return 1
    }

    override fun observePresets(): Flow<List<UserPresetEntity>> = presets.map { it.values.sortedBy { preset -> preset.name } }

    override suspend fun savePreset(preset: UserPresetEntity) {
        presets.value += preset.name to preset
    }

    override suspend fun copyPreset(source: String, target: String): Long {
        val preset = presets.value[source] ?: return -1
        if (target in presets.value) return -1
        savePreset(preset.copy(name = target))
        return 1
    }

    override suspend fun renamePreset(source: String, target: String): Int {
        if (copyPreset(source, target) == -1L) return 0
        deletePreset(source)
        return 1
    }

    override suspend fun deletePreset(name: String) {
        presets.value -= name
    }

    override suspend fun deleteById(id: Long) {
        projects.remove(id)
        changes.value++
    }

    override suspend fun countByAsset(assetId: Long): Int = projects.values.count { it.assetId == assetId }

    override suspend fun deleteAsset(assetId: Long) {
        assets.remove(assetId)
    }

    override suspend fun assetFileNames(): List<String> {
        onListAssets()
        val names = assets.values.map { it.fileName }
        yield() // Room menjalankan query di thread lain, jadi pemanggil lain bisa menyela di sini.
        return names
    }

    override suspend fun recordingFileNames(): List<String> =
        assets.values.filter { it.origin == "RECORDING" }.map { it.fileName }

    override suspend fun hasMissingAssets(): Boolean = projects.values.any { it.assetId !in assets }

    override suspend fun pendingDeletes(includeProtected: Boolean): List<String> =
        if (includeProtected) (pending + protectedPending).toList() else pending.toList()

    override suspend fun addPendingDelete(fileName: String) {
        protectedPending -= fileName
        pending += fileName
    }

    override suspend fun removePendingDelete(fileName: String) {
        pending -= fileName
        protectedPending -= fileName
    }

    override fun observeGroups(): Flow<List<ProjectGroupEntity>> = groupChanges.map {
        groups.values.sortedWith(compareBy<ProjectGroupEntity> { it.name.lowercase() }.thenBy { it.id })
    }

    override suspend fun insertGroup(group: ProjectGroupEntity): Long {
        val id = nextGroup++
        groups[id] = group.copy(id = id)
        groupChanges.value++
        return id
    }

    override suspend fun renameGroup(id: Long, name: String) {
        val current = groups[id] ?: return
        groups[id] = current.copy(name = name)
        groupChanges.value++
    }

    override suspend fun deleteGroup(id: Long) {
        if (groups.remove(id) == null) return
        var touched = false
        projects.entries.toList().forEach { (pid, p) ->
            if (p.groupId == id) {
                projects[pid] = p.copy(groupId = null)
                touched = true
            }
        }
        groupChanges.value++
        if (touched) changes.value++
    }

    override suspend fun setProjectsGroup(ids: List<Long>, groupId: Long?) {
        val idSet = ids.toSet()
        var touched = false
        projects.entries.toList().forEach { (pid, p) ->
            if (pid in idSet && p.groupId != groupId) {
                projects[pid] = p.copy(groupId = groupId)
                touched = true
            }
        }
        if (touched) changes.value++
    }
}
