package app.seerah.content.db

import app.seerah.model.ExplorationCorpus

/** Reads the summary and lightweight records from one open content generation. */
internal suspend fun SeerahContentDatabase.readExplorationCorpus(meta: MetaEntity): ExplorationCorpus =
    ExplorationCorpus(
        summary = meta.toModel(),
        phases = phaseDao().getAll().map { it.toModel() },
        sources = sourceDao().getAll().map { it.toModel() }.associateBy { it.id },
        places = placeDao().getAll().map { it.toModel() },
        areas = areaDao().getAll().map { it.toModel() },
        routes = routeDao().getAll().map { it.toModel() },
        events = eventDao().getAll().map { it.toModel() },
        storySummaries = storyDao().getSummaries().map { it.toModel() },
    )
