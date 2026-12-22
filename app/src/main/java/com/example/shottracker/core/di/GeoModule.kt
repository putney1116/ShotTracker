package com.example.shottracker.core.di

import com.example.shottracker.core.geo.GeocodingService
import com.example.shottracker.domain.geo.StateLookup
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class GeoModule {

    @Binds
    abstract fun bindStateLookup(service: GeocodingService): StateLookup
}
