package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.colorimeter.ColorMeterViewModel
import com.example.data.calctape.CalcTapeConverters
import com.example.data.calctape.CalcTapeDao
import com.example.data.calctape.CalcTapeEntity
import com.example.data.materials.ChemicalMaterial
import com.example.data.materials.ChemicalMaterialDao
import com.example.data.references.FolderEntity
import com.example.data.references.PageFtsEntity
import com.example.data.references.PaperEntity
import com.example.data.references.PaperFtsEntity
import com.example.data.references.ReferenceDao
import com.example.data.references.ScientificReferenceDao
import com.example.data.references.ScientificReferenceEntity
import com.example.ui.calculators.multitimer.TimerDao
import com.example.ui.calculators.multitimer.TimerEntity
import com.example.ui.calculators.phstrip.PhCalibrationDao
import com.example.ui.calculators.phstrip.PhReferenceEntity
import com.example.ui.calculators.phstrip.PhReferenceTypeConverters
import com.example.ui.calculators.tlc.TlcDao
import com.example.ui.calculators.tlc.TlcPlateEntry
import com.example.ui.calculators.tlc.TlcReactionProfile
import com.example.ui.calculators.tlc.TlcSpot
import com.example.ui.calculators.tlc.TlcTypeConverters
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.prelab.data.PreLabDao
import com.example.ui.prelab.data.PreLabSheetEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerDao

@Database(
    entities = [
        ChemicalMaterial::class,
        LabNote::class,
        PhReferenceEntity::class,
        LabTask::class,
        ChemicalSafetyInfo::class,
        WorkflowStage::class,
        WorkflowProject::class,
        TimerEntity::class,
        LuxMeasurementEntity::class,
        VoicePairLogEntity::class,
        OfflineSdsEntity::class,
        MindMapWorkflowEntity::class,
        ColorMeasurementEntity::class,
        ScientificReferenceEntity::class,
        PaperEntity::class,
        FolderEntity::class,
        PaperFtsEntity::class,
        PageFtsEntity::class,
        CalcTapeEntity::class,
        TlcReactionProfile::class,
        TlcPlateEntry::class,
        TlcSpot::class,
        ResearchProjectEntity::class,
        SavedTaskEntity::class,
        TimeSessionEntity::class,
        PreLabSheetEntity::class
    ],
    version = 32,
    exportSchema = false
)
@TypeConverters(
    NoteBlockConverters::class,
    PhReferenceTypeConverters::class,
    SafetyConverters::class,
    TimerConverters::class,
    WorkflowNodeTypeConverters::class,
    WorkflowTypeConverters::class,
    CalcTapeConverters::class,
    TlcTypeConverters::class
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chemicalMaterialDao(): ChemicalMaterialDao
    abstract fun labNoteDao(): LabNoteDao
    abstract fun labTaskDao(): LabTaskDao
    abstract fun chemicalSafetyDao(): ChemicalSafetyDao
    abstract fun workflowStageDao(): WorkflowStageDao
    abstract fun workflowDao(): WorkflowDao
    abstract fun timerDao(): TimerDao
    abstract fun luxMeasurementDao(): LuxMeasurementDao
    abstract fun voicePairLogDao(): VoicePairLogDao
    abstract fun sdsDao(): SdsDao
    abstract fun mindMapWorkflowDao(): MindMapWorkflowDao
    abstract fun colorMeasurementDao(): ColorMeasurementDao
    abstract fun scientificReferenceDao(): ScientificReferenceDao
    abstract fun referenceDao(): ReferenceDao
    abstract fun phCalibrationDao(): PhCalibrationDao
    abstract fun calcTapeDao(): CalcTapeDao
    abstract fun tlcDao(): TlcDao
    abstract fun timeTrackerDao(): TimeTrackerDao
    abstract fun preLabDao(): PreLabDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lab_calc_database"
                ).addMigrations(
                    DatabaseProvider.MIGRATION_27_28,
                    DatabaseProvider.MIGRATION_28_29,
                    DatabaseProvider.MIGRATION_29_30,
                    DatabaseProvider.MIGRATION_30_31,
                    DatabaseProvider.MIGRATION_31_32
                )
                 .fallbackToDestructiveMigration()
                 .build().also { INSTANCE = it }
            }
        }
    }
}
