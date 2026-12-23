package id.voca.audio.core.data

import id.voca.audio.core.data.local.AudioAssetEntity
import id.voca.audio.core.data.local.EffectProjectEntity
import id.voca.audio.core.data.local.LibraryDao
import id.voca.audio.core.data.local.ProjectWithAsset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.yield

/** DAO di memori untuk tes JVM. Fungsi gabungan (`@Transaction`) memakai implementasi asli dari [LibraryDao]. */
class FakeLibraryDao : LibraryDao {
    val assets = linkedMapOf<Long, AudioAssetEntity>()
    val projects = linkedMapOf<Long, EffectProjectEntity>()
    val pending = linkedSetOf<String>()
    private var nextAsset = 1L
    private var nextProject = 1L

    /** Dipanggil saat daftar berkas audio dibaca, untuk meniru kejadian di tengah pemulihan. */
    var onListAssets: () -> Unit = {}
    /** Nama berkas yang gagal dicatat, meniru penyimpanan penuh. */
    var failingFileName: String? = null

    private fun withAsset(p: EffectProjectEntity) = ProjectWithAsset(p, assets.getValue(p.assetId))

    override fun observeAll(): Flow<List<ProjectWithAsset>> = flowOf(projects.values.map(::withAsset))

    override suspend fun get(id: Long): ProjectWithAsset? = projects[id]?.let(::withAsset)

    override suspend fun insert(project: EffectProjectEntity): Long {
        val id = nextProject++
        projects[id] = project.copy(id = id)
        return id
    }

    override suspend fun insertAsset(asset: AudioAssetEntity): Long {
        check(asset.fileName != failingFileName) { "database or disk is full" }
        check(assets.values.none { it.fileName == asset.fileName }) { "UNIQUE constraint failed: ${asset.fileName}" }
        val id = nextAsset++
        assets[id] = asset.copy(id = id)
        return id
    }

    override suspend fun update(project: EffectProjectEntity) {
        projects[project.id] = project
    }

    override suspend fun deleteById(id: Long) {
        projects.remove(id)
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

    override suspend fun pendingDeletes(): List<String> = pending.toList()

    override suspend fun addPendingDelete(fileName: String) {
        pending += fileName
    }

    override suspend fun removePendingDelete(fileName: String) {
        pending -= fileName
    }
}
