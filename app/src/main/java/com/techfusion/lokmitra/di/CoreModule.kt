package com.techfusion.lokmitra.di

import com.techfusion.lokmitra.core.common.DefaultDispatcherProvider
import com.techfusion.lokmitra.core.common.DispatcherProvider
import com.techfusion.lokmitra.core.permissions.PermissionChecker
import com.techfusion.lokmitra.core.permissions.PermissionHelper
import com.techfusion.lokmitra.core.security.KeystoreTokenStorage
import com.techfusion.lokmitra.core.security.TokenStorage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreModule {

    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindTokenStorage(impl: KeystoreTokenStorage): TokenStorage

    @Binds
    @Singleton
    abstract fun bindPermissionChecker(impl: PermissionHelper): PermissionChecker
}
