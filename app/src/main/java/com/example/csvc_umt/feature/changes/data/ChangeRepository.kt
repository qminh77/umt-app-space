package com.example.csvc_umt.feature.changes.data

import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import kotlinx.serialization.json.JsonObject

internal class ChangeRepository(
    private val api: ChangeApi,
    private val account: AccountRepository,
) {
    suspend fun options(s: Session, id: String, query: String) =
        account.authorized(s, true) { api.options(s, id, query.ifBlank { null }).items }

    suspend fun send(s: Session, id: String, body: JsonObject, previous: ChangeRequest?) =
        account.authorized(s, false) {
            when {
                previous != null -> api.resubmit(s, previous.id, body)
                else -> api.amend(s, id, body)
            }
        }

}
