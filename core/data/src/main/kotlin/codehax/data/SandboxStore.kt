package codehax.data

/** The file every program has. It runs last, so it sees what the others declare. */
const val PROGRAM_MAIN = "main.hax"

/** A program of the sandbox, as its list shows it. */
data class ProgramInfo(
    val id: Long,
    val name: String,
    val files: Int,
    val editedAt: Long,
)

data class ProgramFile(
    val name: String,
    val content: String,
)

/** @property files in the order they run, [PROGRAM_MAIN] last */
data class Program(
    val id: Long,
    val name: String,
    val files: List<ProgramFile>,
)

/** The player's own programs. Writes return at once and are applied in the order they were made. */
interface SandboxStore {
    /** The one edited last comes first. Includes every write made before the call. */
    suspend fun loadPrograms(): List<ProgramInfo>

    /** Null when there is none with this [id]. */
    suspend fun loadProgram(id: Long): Program?

    /** @return the id of the new program */
    suspend fun createProgram(
        name: String,
        files: List<ProgramFile>,
    ): Long

    fun renameProgram(
        id: Long,
        name: String,
    )

    fun deleteProgram(id: Long)

    /** Writes over the file [name], or adds it: a new one runs after the others and before the main one. */
    fun saveProgramFile(
        id: Long,
        name: String,
        content: String,
    )

    fun renameProgramFile(
        id: Long,
        name: String,
        newName: String,
    )

    fun deleteProgramFile(
        id: Long,
        name: String,
    )
}

/** Forgets everything with the process: for tests and previews. */
class InMemorySandboxStore(
    private val now: () -> Long = System::currentTimeMillis,
) : SandboxStore {
    private class Saved(
        var name: String,
        val files: MutableList<ProgramFile>,
        var editedAt: Long,
    )

    private val programs = mutableMapOf<Long, Saved>()
    private var lastId = 0L

    override suspend fun loadPrograms() =
        programs
            .map { (id, saved) -> ProgramInfo(id, saved.name, saved.files.size, saved.editedAt) }
            .sortedWith(compareByDescending<ProgramInfo> { it.editedAt }.thenByDescending { it.id })

    override suspend fun loadProgram(id: Long) =
        programs[id]?.let { saved -> Program(id, saved.name, saved.files.sortedBy { it.name == PROGRAM_MAIN }) }

    override suspend fun createProgram(
        name: String,
        files: List<ProgramFile>,
    ): Long {
        programs[++lastId] = Saved(name, files.toMutableList(), now())
        return lastId
    }

    override fun renameProgram(
        id: Long,
        name: String,
    ) = change(id) { it.name = name }

    override fun deleteProgram(id: Long) {
        programs -= id
    }

    override fun saveProgramFile(
        id: Long,
        name: String,
        content: String,
    ) = change(id) { saved ->
        val at = saved.files.indexOfFirst { it.name == name }
        if (at < 0) saved.files += ProgramFile(name, content) else saved.files[at] = ProgramFile(name, content)
    }

    override fun renameProgramFile(
        id: Long,
        name: String,
        newName: String,
    ) = change(id) { saved ->
        val at = saved.files.indexOfFirst { it.name == name }
        if (at >= 0) saved.files[at] = saved.files[at].copy(name = newName)
    }

    override fun deleteProgramFile(
        id: Long,
        name: String,
    ) = change(id) { saved -> saved.files.removeAll { it.name == name } }

    private fun change(
        id: Long,
        apply: (Saved) -> Unit,
    ) {
        val saved = programs[id] ?: return
        apply(saved)
        saved.editedAt = now()
    }
}
