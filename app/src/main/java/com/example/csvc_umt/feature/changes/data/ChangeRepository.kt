package com.example.csvc_umt.feature.changes.data

import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository
import kotlinx.serialization.json.JsonObject

internal class ChangeRepository(
    private val api: ChangeApi,
    private val account: AccountRepository,
) {
    suspend fun list(s: Session, id: String) =
        account.authorized(s, true) {
            (api.amendments(s, id) + api.interventions(s, id)).sortedByDescending(
                ChangeRequest::createdAt
            )
        }

    suspend fun options(s: Session, id: String, query: String) =
        account.authorized(s, true) { api.options(s, id, query.ifBlank { null }).items }

    suspend fun context(s: Session, id: String, request: ChangeRequest) =
        account.authorized(s, true) { api.context(s, id, request.id) }

    suspend fun send(s: Session, id: String, body: JsonObject, previous: ChangeRequest?) =
        account.authorized(s, false) {
            when {
                previous != null -> api.resubmit(s, previous.id, body)
                "operation" in body -> api.intervene(s, id, body)
                else -> api.amend(s, id, body)
            }
        }

    suspend fun decide(s: Session, request: ChangeRequest, body: JsonObject) =
        account.authorized(s, false) {
            if (request.operation != null) api.decideIntervention(s, request.id, body)
            else api.decideAmendment(s, request.id, body)
        }
}
