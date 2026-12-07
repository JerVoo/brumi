package com.ritmo.di

import com.ritmo.car.CarBridge
import com.ritmo.trip.PhoneCarBridge
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class CarModule {
    @Binds
    abstract fun carBridge(impl: PhoneCarBridge): CarBridge
}
