package com.tech.peba.download

/**
 * Guarda a última playlist/canal buscada, para a tela de seleção abrir na hora
 * (listas grandes não cabem num Intent). Se o app for fechado, a tela busca de novo.
 */
class CollectionCache {

    @Volatile
    private var last: CollectionDetails? = null

    fun put(collection: CollectionDetails) {
        last = collection
    }

    fun get(url: String): CollectionDetails? = last?.takeIf { it.url == url }
}
