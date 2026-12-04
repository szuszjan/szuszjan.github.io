package io.github.szuszjan.rarelab

import io.github.szuszjan.rarelab.demos.hardwareDemos
import io.github.szuszjan.rarelab.demos.mediaDemos
import io.github.szuszjan.rarelab.demos.sensorDemos
import io.github.szuszjan.rarelab.demos.systemDemos
import io.github.szuszjan.rarelab.demos.uiDemos

val CATEGORIES = listOf("Czujniki", "Sprzęt", "Multimedia", "Grafika, tekst i wejście", "System")

val ALL_DEMOS: List<Demo> by lazy {
    (sensorDemos + hardwareDemos + mediaDemos + uiDemos + systemDemos)
        .sortedBy { CATEGORIES.indexOf(it.category) }
}
