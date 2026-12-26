package com.techfusion.lokmitra.domain.repository

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCatalogResult
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDetail

interface SchemesRepository {
    suspend fun fetchSchemesForLocation(
        state: String,
        district: String,
        language: AppLanguage,
        query: String? = null,
        jurisdiction: JurisdictionType? = null,
        category: SchemeCategory? = null
    ): Result<SchemeCatalogResult>

    suspend fun getSchemeDetail(
        schemeId: String,
        state: String,
        district: String,
        language: AppLanguage
    ): Result<SchemeDetail>
}
