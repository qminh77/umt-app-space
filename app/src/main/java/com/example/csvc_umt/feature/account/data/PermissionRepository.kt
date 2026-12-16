package com.example.csvc_umt.feature.account.data

import com.example.csvc_umt.core.network.ApiResult
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session

fun interface PermissionRepository {
    suspend fun load(session: Session): ApiResult<PermissionPolicy>
}
