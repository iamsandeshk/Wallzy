package com.the1ux.wallzy.engine

import com.the1ux.wallzy.engine.image.MlKitSubjectSegmenter
import com.the1ux.wallzy.engine.image.SubjectSegmenter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface EngineModule {
    @Binds
    fun subjectSegmenter(impl: MlKitSubjectSegmenter): SubjectSegmenter
}
