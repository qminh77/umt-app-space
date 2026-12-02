package com.example.csvc_umt.feature.notifications.data

import com.example.csvc_umt.core.network.PageQuery
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.account.data.AccountRepository

internal class NotificationRepository(
    private val api: NotificationApi,
    private val account: AccountRepository,
) {
    suspend fun list(session: Session, unreadOnly: Boolean, page: PageQuery) =
        account.authorized(session, readOnly = true) {
            api.list(session, unreadOnly, page.page, page.limit)
        }

    suspend fun read(session: Session, id: String) =
        account.authorized(session, readOnly = false) { api.read(session, id) }

    suspend fun readAll(session: Session) =
        account.authorized(session, readOnly = false) { api.readAll(session) }
}
