package codehax.map

import codehax.content.ChallengeLoader
import codehax.content.Curriculum
import java.io.File

private val SIDE =
    File("../../content/challenges")
        .walkTopDown()
        .filter { it.name == ChallengeLoader.FILE_NAME }
        .map { ChallengeLoader.parse(it.readText()) }
        .filter { Curriculum.sideTrack(it.chapter) != null }
        .toList()

/** Stands in for the functions chapter, which opens the first side tracks. */
private val FUNCTIONS = CHALLENGES.first { it.id == "act1_sum_to" }.copy(id = "functions", chapter = "functions")

internal val WITH_SIDE = CHALLENGES + FUNCTIONS + SIDE

private val BOSSES =
    File("../../content/challenges")
        .walkTopDown()
        .filter { it.name == ChallengeLoader.FILE_NAME }
        .map { ChallengeLoader.parse(it.readText()) }
        .filter { Curriculum.boss(it.chapter) != null }
        .toList()

internal val WITH_BOSS = CHALLENGES + BOSSES

/** The mission that ends Act III. */
internal val FINALE =
    File("../../content/challenges")
        .walkTopDown()
        .filter { it.name == ChallengeLoader.FILE_NAME }
        .map { ChallengeLoader.parse(it.readText()) }
        .first { it.chapter == Curriculum.FINALE }
