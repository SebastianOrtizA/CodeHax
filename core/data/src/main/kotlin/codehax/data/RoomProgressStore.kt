package codehax.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DATABASE = "codehax.db"

class RoomProgressStore internal constructor(
    private val database: CodeHaxDatabase,
) : ProgressStore,
    SandboxStore {
    private val dao = database.progressDao()

    // One at a time, so a later write is never overtaken. The scope is the store's own, so a write
    // still happens when the screen that asked for it is already gone.
    private val queue = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + queue)

    override suspend fun load(challengeId: String): SavedChallenge =
        withContext(queue) {
            SavedChallenge(
                progress(challengeId),
                dao.solutions(challengeId).associate { it.file to it.content },
            )
        }

    override suspend fun loadProgress(): Map<String, Progress> =
        withContext(queue) {
            dao.allProgress().associate { it.challengeId to it.toProgress() }
        }

    override suspend fun loadTools(): List<SavedTool> =
        withContext(queue) { dao.tools().map { SavedTool(it.name, it.source, it.changedAt) } }

    override suspend fun toolUses(): Map<String, Int> =
        withContext(queue) { countImports(dao.allSolutions().map { it.challengeId to it.content }) }

    override fun saveTool(
        name: String,
        source: String,
        replaces: String?,
    ) {
        val at = System.currentTimeMillis()
        scope.launch {
            if (replaces != null && replaces != name) dao.deleteTool(replaces)
            if (dao.tools().none { it.name == name && it.source == source }) dao.save(ToolRow(name, source, at))
        }
    }

    override fun deleteTool(name: String) {
        scope.launch { dao.deleteTool(name) }
    }

    override fun saveFile(
        challengeId: String,
        name: String,
        content: String,
    ) {
        val at = System.currentTimeMillis()
        scope.launch { dao.save(SolutionRow(challengeId, name, content, at)) }
    }

    override suspend fun loadPrograms(): List<ProgramInfo> =
        withContext(queue) {
            val files = dao.allProgramFiles().groupingBy { it.programId }.eachCount()
            dao.programs().map { ProgramInfo(it.id, it.name, files[it.id] ?: 0, it.editedAt) }
        }

    override suspend fun loadProgram(id: Long): Program? =
        withContext(queue) {
            dao.program(id)?.let { row ->
                val files = dao.programFiles(id).sortedBy { it.name == PROGRAM_MAIN }
                Program(id, row.name, files.map { ProgramFile(it.name, it.content) })
            }
        }

    override suspend fun createProgram(
        name: String,
        files: List<ProgramFile>,
    ): Long =
        withContext(queue) {
            val id = dao.add(ProgramRow(0, name, System.currentTimeMillis()))
            files.forEachIndexed { i, file -> dao.save(ProgramFileRow(id, file.name, file.content, i)) }
            id
        }

    override fun renameProgram(
        id: Long,
        name: String,
    ) = edit(id) { dao.renameProgram(id, name) }

    override fun deleteProgram(id: Long) {
        scope.launch {
            dao.deleteProgramFiles(id)
            dao.deleteProgram(id)
        }
    }

    override fun saveProgramFile(
        id: Long,
        name: String,
        content: String,
    ) = edit(id) {
        val files = dao.programFiles(id)
        val position = files.find { it.name == name }?.position ?: ((files.maxOfOrNull { it.position } ?: -1) + 1)
        dao.save(ProgramFileRow(id, name, content, position))
    }

    override fun renameProgramFile(
        id: Long,
        name: String,
        newName: String,
    ) = edit(id) { dao.renameProgramFile(id, name, newName) }

    override fun deleteProgramFile(
        id: Long,
        name: String,
    ) = edit(id) { dao.deleteProgramFile(id, name) }

    /** A change to a program that is still there, which also makes it the one edited last. */
    private fun edit(
        id: Long,
        change: () -> Unit,
    ) {
        val at = System.currentTimeMillis()
        scope.launch {
            if (dao.program(id) == null) return@launch
            change()
            dao.touchProgram(id, at)
        }
    }

    override fun update(
        challengeId: String,
        change: (Progress) -> Progress,
    ) {
        val at = System.currentTimeMillis()
        scope.launch {
            val new = change(progress(challengeId))
            val row =
                ProgressRow(challengeId, new.bestStars, new.hintsShown, new.misses, at, new.openedAt, new.freeHint)
            dao.save(row)
        }
    }

    private fun progress(challengeId: String) = dao.progress(challengeId)?.toProgress() ?: Progress()

    private fun ProgressRow.toProgress() = Progress(bestStars, hintsShown, misses, openedAt, freeHint)

    /** For tests, which open the same database again. */
    internal fun close() = database.close()

    companion object {
        @Volatile private var instance: RoomProgressStore? = null

        /** One per process: two would not keep their writes in order. */
        fun get(context: Context): RoomProgressStore =
            instance ?: synchronized(this) {
                instance ?: open(context).also { instance = it }
            }

        internal fun open(context: Context) =
            RoomProgressStore(
                Room
                    .databaseBuilder(context.applicationContext, CodeHaxDatabase::class.java, DATABASE)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build(),
            )
    }
}
