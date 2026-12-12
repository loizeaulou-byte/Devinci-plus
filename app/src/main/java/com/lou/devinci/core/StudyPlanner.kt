package com.lou.devinci.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Une épreuve à réviser : examen ou rattrapage de l'EDT, colle, ou CC ajouté depuis une annonce Moodle. */
data class Assessment(
    val date: ZonedDateTime,
    val title: String,
    val code: String?,
    val kind: Kind,
) {
    enum class Kind(val label: String, val sessions: Int) { EXAM("Examen", 3), CC("CC", 2), COLLE("Colle", 1) }

    /** Clé de matière : code module si connu, sinon titre sans accents. */
    val subjectKey: String get() = code ?: Text.normalize(title)

    companion object {
        /** Les épreuves visibles dans l'EDT : types Examen / Rattrapage, et les colles. */
        fun fromEvents(events: List<CourseEvent>): List<Assessment> = events.mapNotNull { e ->
            val kind = when {
                e.isExam -> Kind.EXAM
                Text.normalize(e.title).contains("colle") -> Kind.COLLE
                else -> null
            } ?: return@mapNotNull null
            Assessment(e.start, e.title, e.code, kind)
        }.distinctBy { Triple(it.date.toLocalDate(), it.subjectKey, it.kind) }
    }
}

/** Créneau de travail proposé par l'appli : préparer un TD ou réviser une épreuve. */
data class StudySlot(
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    /** Le TD à préparer, si c'est un créneau de TD. */
    val forEvent: CourseEvent? = null,
    /** L'épreuve à réviser, si c'est une séance de révision. */
    val forAssessment: Assessment? = null,
    /** Pour une révision : numéro de la séance et nombre total ("2/3"). */
    val session: Int = 0,
    val sessions: Int = 0,
    /** Séance ajoutée par toi avec le « + » (identifiant), null si l'appli l'a proposée. */
    val ownId: String? = null,
    /** Nom libre que tu as donné à ta séance (« Colles », « Fiches »…), sans épreuve associée. */
    val label: String? = null,
) {
    val isRevision: Boolean get() = forAssessment != null || label != null
    val isOwn: Boolean get() = ownId != null
    val subject: String get() = label ?: forEvent?.title ?: forAssessment?.title ?: "Révisions"
    val code: String? get() = forEvent?.code ?: forAssessment?.code
    val title: String
        get() = when {
            forEvent != null -> "Préparer TD $subject"
            ownId != null -> "Réviser $subject (ma séance)"
            else -> "Réviser $subject (${forAssessment?.kind?.label ?: ""} $session/$sessions)"
        }
}

/**
 * Place des créneaux de travail le soir.
 *
 * TD : un créneau par matière pour chaque TD du lendemain, sinon de l'avant-veille.
 * Révisions : [Assessment.Kind.sessions] séances dans les [revisionWindowDays] jours avant l'épreuve,
 * espacées (J-1, J-3, J-5… puis les soirs restants), placées après les créneaux de TD.
 *
 * En semaine, un soir est libre si le dernier cours finit avant [latestClassEnd] (20h) ; on commence [breakAfterClass]
 * après le dernier cours, jamais avant [earliestStart], et on s'arrête à [dayEnd].
 * Le week-end, pas de soir : le matin de [weekendStart] (9h) à [weekendEnd] (12h30), réparti entre samedi et dimanche.
 *
 * Exemple : lundi tu finis à 17h → mardi TD Algèbre et TD Électricité → lundi 17h30-18h30 Algèbre, 18h40-19h40 Électricité.
 */
private val holidays = setOf(1 to 1, 5 to 1, 5 to 8, 7 to 14, 8 to 15, 11 to 1, 11 to 11, 12 to 25)

class StudyPlanner(
    private val zone: ZoneId = ZoneId.of("Europe/Paris"),
    private val latestClassEnd: LocalTime = LocalTime.of(20, 0),
    private val earliestStart: LocalTime = LocalTime.of(17, 0),
    private val dayEnd: LocalTime = LocalTime.of(22, 0),
    private val breakAfterClass: Duration = Duration.ofMinutes(30),
    private val slotLength: Duration = Duration.ofMinutes(60),
    private val pause: Duration = Duration.ofMinutes(10),
    private val tdTypes: Set<String> = setOf("TD"),
    private val revisionWindowDays: Int = 7,
    private val weekendStart: LocalTime = LocalTime.of(9, 0),
    private val weekendEnd: LocalTime = LocalTime.of(12, 30),
    /** Vacances (semaine sans cours) : révisions possibles de 9h à 18h. */
    private val vacationStart: LocalTime = LocalTime.of(9, 0),
    private val vacationEnd: LocalTime = LocalTime.of(18, 0),
    /** Pour un examen qui suit des vacances : séances en plus pendant les [vacationWindowDays] jours d'avant. */
    private val vacationExtraSessions: Int = 3,
    private val vacationWindowDays: Int = 24,
) {
    fun plan(
        events: List<CourseEvent>,
        today: LocalDate,
        days: Int = 7,
        assessments: List<Assessment> = Assessment.fromEvents(events),
    ): List<StudySlot> {
        val byDay = events.groupBy { it.start.toLocalDate() }
        val lastDay = today.plusDays(days.toLong())
        val nextFree = mutableMapOf<LocalDate, ZonedDateTime?>()
        fun isWeekend(d: LocalDate) = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
        val firstCourseDay = byDay.keys.minOrNull()
        val lastCourseDay = byDay.keys.maxOrNull()
        /**
         * Vacances : un jour de semaine dont toute la semaine (lundi → vendredi) est sans aucun cours,
         * entre deux périodes de cours de l'EDT (pas avant le début ni après la fin de l'EDT).
         */
        fun isVacation(d: LocalDate): Boolean {
            if (isWeekend(d) || firstCourseDay == null || lastCourseDay == null) return false
            val monday = d.minusDays((d.dayOfWeek.value - 1).toLong())
            if (!monday.isAfter(firstCourseDay) || !monday.plusDays(4).isBefore(lastCourseDay)) return false
            return (0L..4L).none { byDay.containsKey(monday.plusDays(it)) }
        }
        /** Fin de la plage de travail : 22h en semaine, [weekendEnd] le week-end (matin seulement). */
        fun endOf(d: LocalDate): LocalTime = when {
            isWeekend(d) -> weekendEnd
            isVacation(d) -> vacationEnd
            else -> dayEnd
        }
        fun freeFrom(d: LocalDate): ZonedDateTime? = nextFree.getOrPut(d) {
            if (isVacation(d)) d.atTime(vacationStart).atZone(zone) // vacances : la journée est libre
            else if (isWeekend(d)) {
                // Week-end : le matin à partir de 9h, après un éventuel cours du matin.
                val base = d.atTime(weekendStart).atZone(zone)
                val morningEnd = byDay[d].orEmpty().filter { it.start.toLocalTime().isBefore(weekendEnd) }.maxOfOrNull { it.end }
                val afterClass = morningEnd?.plus(breakAfterClass)
                if (afterClass != null && afterClass.isAfter(base)) afterClass else base
            } else {
                val lastEnd = byDay[d]?.maxOfOrNull { it.end }
                if (lastEnd != null && !lastEnd.toLocalTime().isBefore(latestClassEnd)) null
                else {
                    val base = d.atTime(earliestStart).atZone(zone)
                    val afterClass = lastEnd?.plus(breakAfterClass)
                    if (afterClass != null && afterClass.isAfter(base)) afterClass else base
                }
            }
        }
        val load = mutableMapOf<LocalDate, Int>()
        /** Réserve un créneau ce soir-là si possible. */
        fun take(evening: LocalDate): Pair<ZonedDateTime, ZonedDateTime>? {
            if (evening.isBefore(today) || evening.isAfter(lastDay)) return null
            // Jours fériés fixes (Noël, Nouvel An…) : rien de prévu.
            if ((evening.monthValue to evening.dayOfMonth) in holidays) return null
            val start = freeFrom(evening) ?: return null
            val end = start.plus(slotLength)
            if (end.toLocalTime().isAfter(endOf(evening)) || end.toLocalDate() != evening) return null
            nextFree[evening] = end.plus(pause)
            load[evening] = (load[evening] ?: 0) + 1
            return start to end
        }

        val slots = mutableListOf<StudySlot>()

        // 1) Préparation des TD.
        for (offset in 1..days + 1) {
            val tdDay = today.plusDays(offset.toLong())
            val tds = byDay[tdDay].orEmpty()
                .filter { e -> tdTypes.any { it.equals(e.type, ignoreCase = true) } }
                .sortedBy { it.start }
                .distinctBy { it.code ?: Text.normalize(it.title) }
            for (td in tds) {
                // La veille d'abord, puis l'avant-veille. Si les deux tombent le week-end (TD du lundi),
                // on prend le matin le moins chargé pour répartir entre samedi et dimanche.
                val candidates = listOf(tdDay.minusDays(1), tdDay.minusDays(2))
                val ordered = if (candidates.all(::isWeekend)) candidates.sortedWith(compareBy<LocalDate>({ load[it] ?: 0 }, { it })) else candidates
                for (day in ordered) {
                    val (s, e) = take(day) ?: continue
                    slots += StudySlot(s, e, forEvent = td)
                    break
                }
            }
        }

        // 2) Révisions, épreuve la plus proche d'abord.
        val upcoming = assessments
            .filter { it.date.toLocalDate().isAfter(today) && !it.date.toLocalDate().isAfter(lastDay.plusDays(vacationWindowDays.toLong())) }
            .sortedBy { it.date }
        for (a in upcoming) {
            val examDay = a.date.toLocalDate()
            val order = (1..revisionWindowDays step 2) + (2..revisionWindowDays step 2)
            val placed = mutableListOf<Pair<ZonedDateTime, ZonedDateTime>>()
            for (back in order) {
                if (placed.size == a.kind.sessions) break
                take(examDay.minusDays(back.toLong()))?.let { placed += it }
            }
            // Épreuve juste après des vacances : séances en plus pendant les vacances (un jour sur deux, en partant de la fin).
            val extra = when (a.kind) { Assessment.Kind.EXAM -> vacationExtraSessions; Assessment.Kind.CC -> 1; Assessment.Kind.COLLE -> 0 }
            var added = 0
            var back = revisionWindowDays + 1
            while (added < extra && back <= vacationWindowDays) {
                val day = examDay.minusDays(back.toLong())
                if (isVacation(day)) take(day)?.let { placed += it; added++ }
                back += 2
            }
            placed.sortedBy { it.first }.forEachIndexed { i, (s, e) ->
                slots += StudySlot(s, e, forAssessment = a, session = i + 1, sessions = placed.size)
            }
        }
        return slots.sortedBy { it.start }
    }
}
