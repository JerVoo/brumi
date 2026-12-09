package app.brumi.di

import app.brumi.car.CarBridge
import app.brumi.trip.PhoneCarBridge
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
