package com.casco.kettle.shell.support

import com.casco.kettle.domain.TipProduct

/** A purchase as the store holds it: unconsumed, so either still pending or waiting to be settled. */
data class StorePurchase(
    val skus: List<String>,
    /** Not paid yet: never consumed, since consuming a pending purchase would close it unpaid. */
    val pending: Boolean,
    val token: String,
)

/** How a purchase flow ended, as the store reports it. */
sealed interface PurchaseUpdate {
    data class Bought(
        val purchases: List<StorePurchase>,
    ) : PurchaseUpdate

    /** Backing out of the store's sheet: the common path, and no failure worth a message. */
    data object Cancelled : PurchaseUpdate

    /** The store still holds one of this tier unconsumed, so it refuses another until it's settled. */
    data object AlreadyOwned : PurchaseUpdate

    data object Failed : PurchaseUpdate
}

/**
 * What Support asks of the store, as a boundary its test fakes: the role expo-iap played for RN,
 * except nothing here can be missing from the binary, so every failure is a runtime one and ends in a
 * value rather than a throw.
 */
interface TipBilling {
    /** Connects, and says whether the store is there. [onUpdate] hears every purchase flow's end. */
    suspend fun connect(onUpdate: (PurchaseUpdate) -> Unit): Boolean

    /** The tips the store sells, or null when it couldn't say. */
    suspend fun products(): List<TipProduct>?

    /** Every purchase the store holds unconsumed, or null when it couldn't say. */
    suspend fun purchases(): List<StorePurchase>?

    /** Consuming also acknowledges, and is what lets the same tier be bought again. */
    suspend fun consume(purchase: StorePurchase): Boolean

    /** Opens the store's sheet for [sku]. How it ends arrives at `connect`'s `onUpdate`, never here. */
    fun launch(sku: String)

    fun close()
}
