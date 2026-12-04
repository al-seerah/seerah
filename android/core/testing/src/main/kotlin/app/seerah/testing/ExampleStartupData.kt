package app.seerah.testing

import app.seerah.content.InstalledPackageInfo
import app.seerah.content.PackageKind
import app.seerah.model.BaseSourceMetadata
import app.seerah.model.CalendarAxis
import app.seerah.model.CameraTransition
import app.seerah.model.ContentPackageSummary
import app.seerah.model.ContentText
import app.seerah.model.EventDepth
import app.seerah.model.EventDetail
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoBounds
import app.seerah.model.GeoPoint
import app.seerah.model.HistoricalDate
import app.seerah.model.KnownAccuracy
import app.seerah.model.MapCredit
import app.seerah.model.MapMetadata
import app.seerah.model.MapSourcesMetadata
import app.seerah.model.MapTargetRef
import app.seerah.model.Phase
import app.seerah.model.Place
import app.seerah.model.PlaceKind
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceReference
import app.seerah.model.PlaceState
import app.seerah.model.ReliefEncoding
import app.seerah.model.ReliefSourceMetadata
import app.seerah.model.SeerahEvent
import app.seerah.model.ShotSize
import app.seerah.model.Situation
import app.seerah.model.SourceCitation
import app.seerah.model.SourceKind
import app.seerah.model.SourceWork
import app.seerah.model.StateStart
import app.seerah.model.StepCamera
import app.seerah.model.StepPanel
import app.seerah.model.StepTime
import app.seerah.model.Story
import app.seerah.model.StoryChapter
import app.seerah.model.StoryScene
import app.seerah.model.StoryStep
import app.seerah.model.StorySummary
import app.seerah.model.TextKind
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility

/** A small corpus using the first synthetic event and its place from `content/example`. */
fun exampleExplorationCorpus(generation: Long = 1, packageVersion: Int = 1): ExplorationCorpus {
    val time = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 2)
    val phase = Phase("example-phase", order = 1, title = "مثال: مرحلة")
    val place = Place(
        id = "example-port",
        kind = PlaceKind.PORT,
        location = PlaceLocation.OnMap(KnownAccuracy.GENERAL, GeoPoint(lat = 20.62, lon = 58.91)),
        visibility = Visibility.ALWAYS,
        prominence = 1,
        states = listOf(PlaceState(StateStart.Baseline, "Synthetic port", exists = true)),
    )
    return ExplorationCorpus(
        summary = ContentPackageSummary(
            contentSchema = 1,
            contentVersion = "0.0.0-example",
            packageVersion = packageVersion,
            generation = generation,
            minTimelinePoint = time,
            maxTimelinePoint = time,
        ),
        phases = listOf(phase),
        sources = emptyMap(),
        places = listOf(place),
        areas = emptyList(),
        routes = emptyList(),
        events = listOf(
            SeerahEvent(
                id = "example-first-event",
                phaseId = phase.id,
                order = 1,
                kind = EventKind.MIGRATION,
                depth = EventDepth.DEEP,
                title = "Synthetic first event",
                date = HistoricalDate.Year(time),
                where = EventLocation.SinglePlace(place.id, KnownAccuracy.GENERAL),
                visibility = Visibility.ALWAYS,
                prominence = 1,
            ),
        ),
        storySummaries = listOf(
            StorySummary("example-story", sortOrder = 0, title = "Synthetic walkthrough", chapterCount = 1),
        ),
    )
}

/** The matching synthetic story from `content/example/stories/example-story.yaml`. */
fun exampleStory(): Story {
    val time = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 2)
    return Story(
        id = "example-story",
        title = "Synthetic walkthrough",
        chapters = listOf(
            StoryChapter(
                id = "example-chapter",
                phaseId = "example-phase",
                order = 1,
                title = "Synthetic chapter",
                scenes = listOf(
                    StoryScene(
                        id = "example-scene",
                        eventId = "example-first-event",
                        order = 1,
                        title = "Synthetic scene",
                        steps = listOf(
                            StoryStep(
                                id = "example-step",
                                order = 1,
                                camera = StepCamera.Frame(
                                    targets = listOf(MapTargetRef.PlaceRef("example-port")),
                                    shot = ShotSize.WIDE,
                                    transition = CameraTransition.CUT,
                                ),
                                time = StepTime.At(time),
                                panel = StepPanel(titleCard = true, textIds = listOf("example-text")),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )
}

/** Synthetic package identity with placeholder paths. No files are created. */
fun exampleInstalledPackageInfo(kind: PackageKind, generation: Long = 1, version: Int = 1): InstalledPackageInfo {
    val root = "example-packages/${kind.wireName}/$generation"
    return InstalledPackageInfo(
        kind = kind,
        version = version,
        generation = generation,
        keyId = "example-key",
        publicKeySha256 = "0".repeat(64),
        rootDirPath = root,
        dataDirPath = "$root/data",
        retainedArchivePath = if (kind == PackageKind.CONTENT) "$root/package.zip" else null,
    )
}

/** Synthetic map metadata covering the example port, with placeholder archive names. */
fun exampleMapMetadata(): MapMetadata {
    val bounds = GeoBounds(west = 58.0, south = 20.0, east = 60.0, north = 22.0)
    return MapMetadata(
        tileSchema = 1,
        cameraBounds = bounds,
        dataExtent = bounds,
        minZoom = 0.0,
        maxZoom = 6.0,
        sources = MapSourcesMetadata(
            base = BaseSourceMetadata("base.pmtiles", setOf("land", "coast"), minZoom = 0, maxZoom = 6),
            relief = ReliefSourceMetadata(
                "relief.pmtiles",
                ReliefEncoding.PAINTED_RGBA,
                "webp",
                minZoom = 0,
                maxZoom = 6,
            ),
        ),
        credits = listOf(
            MapCredit("example-base", "Synthetic base", "Synthetic base"),
            MapCredit("example-relief", "Synthetic relief", "Synthetic relief"),
        ),
    )
}

/** Multi-phase, multi-text synthetic corpus & detail fixture for Index and Reader tests/screenshots. */
fun exampleRichExplorationCorpus(): ExplorationCorpus {
    val t1 = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 2)
    val t2 = TimelinePoint(CalendarAxis.HIJRI, year = 1, month = 3)
    val t3 = TimelinePoint(CalendarAxis.HIJRI, year = 2, month = 9)
    val phase1 = Phase(id = "phase-intro", order = 1, title = "المرحلة التمهيدية التجريبية", skippable = true)
    val phase2 = Phase(id = "phase-main", order = 2, title = "المرحلة الرئيسية التجريبية", skippable = false)
    val sourceBook = SourceWork(
        id = "example-book",
        kind = SourceKind.HADITH,
        work = "كتاب المثال التجريبي الأول",
        edition = "الطبعة التجريبية الأولى",
        url = "https://example.invalid/book",
    )
    val sourceQuran = SourceWork(
        id = "example-quran",
        kind = SourceKind.QURAN,
        work = "مثال المرجع القرآني التجريبي",
    )
    val sourceCommentary = SourceWork(
        id = "example-sharh",
        kind = SourceKind.COMMENTARY,
        work = "مثال شرح الألفاظ التجريبي",
    )
    val port = Place(
        id = "example-port",
        kind = PlaceKind.PORT,
        location = PlaceLocation.OnMap(KnownAccuracy.GENERAL, GeoPoint(lat = 20.62, lon = 58.91)),
        visibility = Visibility.ALWAYS,
        prominence = 1,
        states = listOf(PlaceState(StateStart.Baseline, "ميناء مصيرة التجريبي", exists = true)),
    )
    val offMapPlace = Place(
        id = "example-offmap-place",
        kind = PlaceKind.SETTLEMENT,
        location = PlaceLocation.OffMap(KnownAccuracy.GENERAL),
        visibility = Visibility.ALWAYS,
        prominence = 2,
        states = listOf(PlaceState(StateStart.Baseline, "بلدة تجريبية خارج النطاق", exists = true)),
    )
    val event1 = SeerahEvent(
        id = "example-intro-event",
        phaseId = phase1.id,
        order = 1,
        kind = EventKind.CALL,
        depth = EventDepth.BRIEF,
        title = "حدث تمهيدي تجريبي",
        date = HistoricalDate.Year(t1),
        where = EventLocation.Unknown,
        visibility = Visibility.ALWAYS,
        prominence = 2,
        eventTextIds = listOf("example-editorial-1"),
    )
    val event2 = SeerahEvent(
        id = "example-rich-event",
        phaseId = phase2.id,
        order = 1,
        kind = EventKind.EXPEDITION,
        depth = EventDepth.DEEP,
        title = "حدث تجريبي متعدد المواقف والنصوص",
        date = HistoricalDate.Month(t2),
        where = EventLocation.SinglePlace(offMapPlace.id, KnownAccuracy.EXACT),
        visibility = Visibility.ALWAYS,
        prominence = 1,
        leadIn = "ملخص تجريبي لا يرتبط بأي حدث تاريخي فعلي.",
        situations = listOf(
            Situation(
                id = "sit-alpha",
                order = 1,
                title = "الموقف التجريبي الأول",
                place = PlaceReference.Known(KnownAccuracy.GENERAL, offMapPlace.id),
                textIds = listOf("example-verse-1", "example-excerpt-1", "example-editorial-2"),
            ),
            Situation(
                id = "sit-beta",
                order = 2,
                title = "الموقف التجريبي الثاني",
                place = PlaceReference.Unknown,
                textIds = listOf("example-narration-full"),
            ),
        ),
        eventTextIds = listOf("example-verse-1", "example-excerpt-1", "example-editorial-2"),
    )
    return ExplorationCorpus(
        summary = ContentPackageSummary(
            contentSchema = 1,
            contentVersion = "0.0.0-example",
            packageVersion = 1,
            generation = 1L,
            minTimelinePoint = t1.yearOnly(),
            maxTimelinePoint = t3.yearOnly(),
        ),
        phases = listOf(phase1, phase2),
        sources = mapOf(
            sourceBook.id to sourceBook,
            sourceQuran.id to sourceQuran,
            sourceCommentary.id to sourceCommentary,
        ),
        places = listOf(port, offMapPlace),
        areas = emptyList(),
        routes = emptyList(),
        events = listOf(event1, event2),
        storySummaries = listOf(
            StorySummary("example-story", sortOrder = 0, title = "مسار تجريبي", chapterCount = 1),
        ),
    )
}

/** Rich synthetic [EventDetail] paired with [exampleRichExplorationCorpus]. */
fun exampleRichEventDetail(): EventDetail {
    val corpus = exampleRichExplorationCorpus()
    val event = corpus.events.first { it.id == "example-rich-event" }
    val fullNarration = ContentText(
        id = "example-narration-full",
        eventId = event.id,
        kind = TextKind.HADITH,
        body = "نص رواية تجريبية كاملة لاختبار القراءة والتكبير وعرض المصدر والنسخ والمشاركة في المعاينة.",
        source = SourceCitation("example-book", "١١٢"),
        explanation = "توضيح تجريبي لمعاني الألفاظ يظهر عند الطلب.",
        explanationSource = SourceCitation("example-sharh", "٢ / ٤٥"),
    )
    val excerptNarration = ContentText(
        id = "example-excerpt-1",
        eventId = event.id,
        kind = TextKind.HADITH,
        body = "مقتطف تجريبي من النص الأصلي لاختبار الشارة والانتقال إلى النص الكامل.",
        source = SourceCitation("example-book", "١١٢"),
        excerptOfTextId = fullNarration.id,
        explanation = "شرح تجريبي مختصر يُعرض داخل القسم القابل للطي.",
        explanationSource = SourceCitation("example-sharh", "٢ / ٤٥"),
    )
    val quranText = ContentText(
        id = "example-verse-1",
        eventId = event.id,
        kind = TextKind.QURAN,
        body = "نموذج آية تجريبي بخط أميري للقرآن الكريم لاختبار القارئ",
        source = SourceCitation("example-quran", "٩ : ٤٠"),
    )
    val editorialText = ContentText(
        id = "example-editorial-2",
        eventId = event.id,
        kind = TextKind.EDITORIAL,
        body = "ملاحظة تحريرية تجريبية مفصولة بصرياً عن النصوص الأصلية والمصادر.",
    )
    return EventDetail(
        event = event,
        texts = listOf(editorialText, excerptNarration, quranText, fullNarration),
        sources = corpus.sources,
    )
}

/**
 * Rich multi-chapter, multi-step synthetic [Story] covering every director's toolkit move
 * (`Frame`, `Follow`, `TimeLapse`, `At`, `highlight`, `focusMode`, `reveal`, `drawRoute`,
 * `showMovement`, `showAreaId`, `titleCard`, `textIds`, `linkingSentence`, `exploreHere`,
 * and end-of-story).
 */
fun exampleRichStory(): Story {
    val t1 = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 2)
    val t2 = TimelinePoint(CalendarAxis.HIJRI, year = 1, month = 3)
    val t3 = TimelinePoint(CalendarAxis.HIJRI, year = 2, month = 9)
    return Story(
        id = "example-rich-story",
        title = "مسار المتابعة التجريبي الكامل",
        chapters = listOf(
            StoryChapter(
                id = "rich-chapter-1",
                phaseId = "phase-intro",
                order = 1,
                title = "الفصل التجريبي الأول",
                scenes = listOf(
                    StoryScene(
                        id = "rich-scene-1",
                        eventId = "example-rich-event",
                        order = 1,
                        title = "المشهد التجريبي الأول",
                        steps = listOf(
                            StoryStep(
                                id = "rich-step-1",
                                order = 1,
                                camera = StepCamera.Frame(
                                    targets = listOf(MapTargetRef.PlaceRef("example-port")),
                                    shot = ShotSize.MEDIUM,
                                    transition = CameraTransition.FLY,
                                ),
                                time = StepTime.TimeLapse(t1, t2),
                                highlight = listOf(MapTargetRef.PlaceRef("example-port")),
                                focusMode = true,
                                reveal = listOf(MapTargetRef.PlaceRef("example-port")),
                                drawRoute = app.seerah.model.StepRouteDrawing("example-route", 0, 1),
                                showMovement = app.seerah.model.StepMovement(
                                    fromPlaceId = "example-port",
                                    toPlaceId = "example-offmap-place",
                                    routeId = "example-route",
                                ),
                                showAreaId = "example-area",
                                panel = StepPanel(
                                    titleCard = true,
                                    textIds = listOf("example-verse-1", "example-editorial-2"),
                                    linkingSentence = "جملة ربط تحريرية تجريبية تمهّد للمشهد التالي.",
                                    exploreHere = true,
                                ),
                            ),
                            StoryStep(
                                id = "rich-step-2",
                                order = 2,
                                camera = StepCamera.Follow(
                                    routeId = "example-route",
                                    fromStationIndex = 0,
                                    toStationIndex = 1,
                                    shot = ShotSize.CLOSE,
                                    transition = CameraTransition.PAN,
                                ),
                                time = StepTime.At(t3),
                                highlight = listOf(MapTargetRef.EventRef("example-rich-event")),
                                panel = StepPanel(
                                    titleCard = false,
                                    textIds = listOf("example-excerpt-1"),
                                    linkingSentence = "خاتمة تجريبية للخطوة الأخيرة من المسار.",
                                    exploreHere = false,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )
}
