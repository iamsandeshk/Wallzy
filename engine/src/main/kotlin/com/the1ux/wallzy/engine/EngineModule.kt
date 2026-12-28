package com.the1ux.wallzy.engine

import com.the1ux.wallzy.domain.WallpaperCatalog
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.FavouriteLooks
import com.the1ux.wallzy.engine.image.LookImages
import com.the1ux.wallzy.engine.image.MlKitSubjectSegmenter
import com.the1ux.wallzy.engine.image.SubjectSegmenter
import com.the1ux.wallzy.engine.image.WallpaperImages
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface EngineModule {
    @Binds
    fun subjectSegmenter(impl: MlKitSubjectSegmenter): SubjectSegmenter

    @Binds
    fun catalog(impl: DemoWallpapers): WallpaperCatalog

    @Binds
    fun lookImages(impl: FavouriteLooks): LookImages

    @Binds
    fun images(impl: DemoWallpapers): WallpaperImages
}
