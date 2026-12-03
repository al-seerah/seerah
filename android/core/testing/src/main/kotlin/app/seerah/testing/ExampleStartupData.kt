package app.seerah.testing

import app.seerah.content.InstalledPackageInfo
import app.seerah.content.PackageKind
import app.seerah.model.BaseSourceMetadata
import app.seerah.model.CalendarAxis
import app.seerah.model.CameraTransition
import app.seerah.model.ContentPackageSummary
import app.seerah.model.EventDepth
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
import app.seerah.model.PlaceState
import app.seerah.model.ReliefEncoding
import app.seerah.model.ReliefSourceMetadata
import app.seerah.model.SeerahEvent
import app.seerah.model.ShotSize
import app.seerah.model.StateStart
import app.seerah.model.StepCamera
import app.seerah.model.StepPanel
import app.seerah.model.StepTime
import app.seerah.model.Story
import app.seerah.model.StoryChapter
import app.seerah.model.StoryScene
import app.seerah.model.StoryStep
import app.seerah.model.StorySummary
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
