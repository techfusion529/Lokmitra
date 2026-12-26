package com.techfusion.lokmitra.di

import com.techfusion.lokmitra.core.security.DigiLockerSessionStore
import com.techfusion.lokmitra.core.security.KeystoreDigiLockerSessionStore
import com.techfusion.lokmitra.data.remote.firebase.FirebaseProfileSyncContract
import com.techfusion.lokmitra.data.remote.firebase.FirestoreProfileSync
import com.techfusion.lokmitra.data.repository.FirebaseAuthRepository
import com.techfusion.lokmitra.data.repository.HybridDocumentsRepositoryImpl
import com.techfusion.lokmitra.data.repository.LocalProfileRepository
import com.techfusion.lokmitra.data.repository.SchemeDashboardRepository
import com.techfusion.lokmitra.data.repository.SchemesRepositoryImpl
import com.techfusion.lokmitra.data.repository.UserPreferencesRepositoryImpl
import com.techfusion.lokmitra.domain.repository.AuthRepository
import com.techfusion.lokmitra.domain.repository.DashboardRepository
import com.techfusion.lokmitra.domain.repository.HybridDocumentsRepository
import com.techfusion.lokmitra.domain.repository.ProfileRepository
import com.techfusion.lokmitra.domain.repository.SchemesRepository
import com.techfusion.lokmitra.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(
        impl: UserPreferencesRepositoryImpl
    ): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: FirebaseAuthRepository
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindProfileRepository(
        impl: LocalProfileRepository
    ): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindFirebaseProfileSync(
        impl: FirestoreProfileSync
    ): FirebaseProfileSyncContract

    @Binds
    @Singleton
    abstract fun bindSchemesRepository(
        impl: SchemesRepositoryImpl
    ): SchemesRepository

    @Binds
    @Singleton
    abstract fun bindDashboardRepository(
        impl: SchemeDashboardRepository
    ): DashboardRepository

    @Binds
    @Singleton
    abstract fun bindHybridDocumentsRepository(
        impl: HybridDocumentsRepositoryImpl
    ): HybridDocumentsRepository

    @Binds
    @Singleton
    abstract fun bindDigiLockerSessionStore(
        impl: KeystoreDigiLockerSessionStore
    ): DigiLockerSessionStore
}
