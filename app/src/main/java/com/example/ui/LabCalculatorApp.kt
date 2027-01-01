package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.app.Application
import androidx.navigation.NavType
import com.example.ui.calculators.labtape.CalcArchiveScreen
import com.example.ui.calculators.labtape.SavedLabCalculationsArchiveScreen
import com.example.ui.calculators.labtape.SmartLabTapeScreen
import com.example.ui.calculators.labtape.SmartTapeCalculatorScreen
import com.example.ui.calculators.labtape.LocalLabNavController
import com.example.ui.calculators.labtape.SmartTapeViewModel
import com.example.ui.calculators.buffer.BufferLibraryScreen
import com.example.ui.calculators.buffer.BufferCalculatorScreen
import com.example.ui.calculators.buffer.BufferViewModel
import com.example.ui.calculators.solvent.SolventScreen
import com.example.ui.calculators.solvent.SolventViewModel
import com.example.ui.calculators.dilution.DilutionCalculatorScreen
import com.example.ui.calculators.dilution.DilutionViewModel
import com.example.ui.calculators.serialdilution.SerialDilutionCalculatorScreen
import com.example.ui.calculators.serialdilution.SerialDilutionViewModel
import com.example.ui.calculators.titration.TitrationCalculatorScreen
import com.example.ui.calculators.titration.TitrationViewModel
import com.example.ui.calculators.molarmassgas.MolarMassGasCalculatorScreen
import com.example.ui.calculators.molarmassgas.MolarMassGasViewModel
import com.example.ui.calculators.saltdissolution.SaltDissolutionScreen
import com.example.ui.calculators.saltdissolution.SaltDissolutionViewModel
import com.example.ui.calculators.phadjuster.TargetPhAdjusterScreen
import com.example.ui.calculators.phadjuster.TargetPhAdjusterViewModel
import com.example.ui.calculators.solubility.SolubilityPredictorScreen
import com.example.ui.calculators.raman.RamanAnalyzerScreen
import com.example.ui.calculators.raman.RamanAnalyzerViewModel
import com.example.ui.calculators.nmr.NmrAnalyzerScreen
import com.example.ui.calculators.nmr.NmrAnalyzerViewModel
import com.example.ui.calculators.carbonnmr.CarbonNmrAnalyzerScreen
import com.example.ui.calculators.carbonnmr.CarbonNmrAnalyzerViewModel
import com.example.ui.calculators.heteroatomnmr.HeteroatomNmrScreen
import com.example.ui.calculators.heteroatomnmr.HeteroatomNmrViewModel
import com.example.ui.calculators.structure.StructureAnalyzerScreen
import com.example.ui.calculators.structure.StructureAnalyzerViewModel
import com.example.ui.calculators.normality.NormalityCalculatorScreen
import com.example.ui.calculators.normality.NormalityViewModel
import com.example.ui.calculators.molality.MolalityCalculatorScreen
import com.example.ui.calculators.molality.MolalityViewModel
import com.example.ui.calculators.ppmtomolarity.PpmToMolarityCalculatorScreen
import com.example.ui.calculators.ppmtomolarity.PpmToMolarityViewModel
import com.example.ui.calculators.equationbalancer.ChemicalEquationBalancerScreen
import com.example.ui.calculators.equationbalancer.ChemicalEquationBalancerViewModel
import com.example.ui.calculators.molarmass.MolarMassCalculatorScreen
import com.example.ui.calculators.molarmass.MolarMassViewModel
import com.example.ui.calculators.universalstoichiometry.UniversalStoichiometryScreen
import com.example.ui.calculators.universalstoichiometry.UniversalStoichiometryViewModel
import com.example.ui.calculators.molarity.MolarityCalculatorScreen
import com.example.ui.calculators.molarity.MolarityViewModel
import com.example.ui.calculators.concentration.ConcentrationCalculatorScreen
import com.example.ui.calculators.concentration.ConcentrationViewModel
import com.example.ui.calculators.ir.IrLookupScreen
import com.example.ui.calculators.ir.IrLookupViewModel
import com.example.ui.databases.ChemicalDatabasesScreen
import com.example.ui.databases.ChemicalDatabasesViewModel
import com.example.ui.references.ScientificReferenceCenterScreen
import com.example.ui.calculators.reagentselector.ReagentSelectorScreen
import com.example.ui.calculators.reagentselector.ReagentSelectorViewModel
import com.example.ui.calculators.reagentselector.SmartSynthesisPredictorScreen
import com.example.ui.calculators.synthesisexplorer.SynthesisExplorerScreen
import com.example.ui.calculators.synthesisexplorer.SynthesisExplorerViewModel
import com.example.data.reagents.ReagentRepository
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.CategoryListScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.dashboard.LocalDashboardViewModel
import com.example.ui.audiologger.DualVoiceLoggerScreen
import com.example.ui.workflow.WorkflowMindMapScreen
import com.example.ui.workflow.WorkflowListScreen
import androidx.compose.runtime.CompositionLocalProvider

import com.example.ui.calculators.unitconverter.UnitConverterScreen
import com.example.ui.calculators.unitconverter.UnitConverterViewModel
import com.example.ui.calculators.calibration.CalibrationScreen
import com.example.ui.calculators.calibration.CalibrationViewModel
import com.example.ui.calculators.phstrip.PhStripScreen
import com.example.ui.calculators.phstrip.InteractiveCalibrationScreen
import com.example.ui.calculators.phstrip.PhAnalyzerViewModel
import com.example.ui.calculators.periodictable.PeriodicTableScreen
import com.example.ui.calculators.periodictable.PeriodicTableViewModel
import com.example.ui.calculators.stopwatch.StopwatchScreen
import com.example.ui.calculators.stopwatch.StopwatchViewModel
import com.example.ui.calculators.multitimer.LabTimerScreen
import com.example.ui.calculators.multitimer.LabTimerViewModel
import com.example.ui.safety.Nfpa704Screen
import com.example.ui.safety.ChemicalIncompatibilityScreen
import com.example.ui.safety.emergency.EmergencyFirstAidScreen
import com.example.ui.safety.sds.OfflineSdsScreen
import com.example.ui.safety.sds.OfflineSdsViewModel
import com.example.ui.safety.GhsHazardSymbolsScreen
import com.example.ui.safety.cleaning.CleaningGuideScreen
import com.example.ui.calculators.physical.arrhenius.ArrheniusScreen
import com.example.ui.calculators.physical.arrhenius.ArrheniusViewModel
import com.example.ui.calculators.physical.eyring.EyringScreen
import com.example.ui.calculators.physical.eyring.EyringViewModel
import com.example.ui.calculators.physical.kissinger.KissingerScreen
import com.example.ui.calculators.physical.kissinger.KissingerViewModel
import com.example.ui.calculators.physical.thermal.ROUTE_EYRING_POLANYI
import com.example.ui.calculators.physical.thermal.ROUTE_KISSINGER_THERMAL
import com.example.ui.calculators.physical.shelflife.ROUTE_KINETIC_SHELF_LIFE
import com.example.ui.calculators.physical.shelflife.ShelfLifeScreen
import com.example.ui.calculators.physical.shelflife.ShelfLifeViewModel
import com.example.ui.calculators.physical.kinetics.KineticExperimentsListScreen
import com.example.ui.calculators.physical.kinetics.KineticExperimentsViewModel
import com.example.ui.calculators.physical.kinetics.KineticsModelFitterScreen
import com.example.ui.calculators.physical.thermo.ThermodynamicsScreen
import com.example.ui.calculators.physical.thermo.ThermodynamicsViewModel
import com.example.ui.calculators.physical.colligative.ColligativePropertiesScreen
import com.example.ui.calculators.physical.colligative.ColligativePropertiesViewModel
import com.example.ui.calculators.physical.electro.ElectrochemistryScreen
import com.example.ui.calculators.physical.electro.ElectrochemistryViewModel
import com.example.ui.calculators.physical.realgas.RealGasesScreen
import com.example.ui.calculators.physical.realgas.RealGasesViewModel
import com.example.ui.calculators.physical.spectro.BeerLambertScreen
import com.example.ui.calculators.physical.spectro.BeerLambertViewModel
import com.example.ui.wellness.pomodoro.LabPomodoroScreen
import com.example.ui.wellness.pomodoro.LabPomodoroViewModel
import com.example.ui.wellness.tracker.CaffeineHydrationScreen
import com.example.ui.wellness.tracker.CaffeineHydrationViewModel
import com.example.ui.wellness.ergonomics.ErgonomicsCoachScreen
import com.example.ui.wellness.ergonomics.ErgonomicsCoachViewModel
import com.example.ui.wellness.soundscapes.SoundscapesScreen
import com.example.ui.wellness.soundscapes.SoundscapesViewModel
import com.example.ui.wellness.labflow.LabFlowScreen
import com.example.ui.wellness.labflow.LabFlowViewModel
import com.example.ui.wellness.cipherlab.CipherLabScreen
import com.example.ui.wellness.cipherlab.CipherLabViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.data.settings.ThemePreferencesRepository
import com.example.ui.easteregg.MicroBeakerManager
import com.example.ui.easteregg.MicroBeakerOverlay
import com.example.ui.easteregg.MicroBeakerRewardDialog
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalLabThemeExtras
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.labSurfaceTexture

@Composable
fun LabCalculatorApp(
    pendingOpenRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {}
) {
    val navController = rememberNavController()
    val dashboardViewModel: DashboardViewModel = viewModel()
    val kineticExperimentsViewModel: KineticExperimentsViewModel = viewModel()
    val context = LocalContext.current
    val themeRepository = remember { ThemePreferencesRepository.getInstance(context) }
    val themeMode by themeRepository.themeMode.collectAsStateWithLifecycle()
    val selectedPalette by themeRepository.selectedPalette.collectAsStateWithLifecycle()
    val enableSurfaceTexture by themeRepository.enableSurfaceTexture.collectAsStateWithLifecycle()
    val beakerManager = remember { MicroBeakerManager.getInstance(context) }
    val beakerState by beakerManager.state.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(pendingOpenRoute) {
        val target = pendingOpenRoute
        if (!target.isNullOrBlank()) {
            if (currentRoute != target) {
                navController.navigate(target) {
                    launchSingleTop = true
                }
            }
            onConsumePendingRoute()
        }
    }

    MyApplicationTheme(
        themeMode = themeMode,
        scientificPalette = selectedPalette,
        enableSurfaceTexture = enableSurfaceTexture
    ) {
    val themeExtras = LocalLabThemeExtras.current
    val isDark = LocalIsDarkTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .labSurfaceTexture(
                textureType = themeExtras.surfaceTexture,
                isDark = isDark,
                tintColor = MaterialTheme.colorScheme.primary
            )
    ) {
        CompositionLocalProvider(
            LocalDashboardViewModel provides dashboardViewModel,
            LocalLabNavController provides navController
        ) {
            NavHost(navController = navController, startDestination = "dashboard") {
        composable("dashboard") {
            DashboardScreen(
                dashboardViewModel = dashboardViewModel,
                onNavigateToCategory = { categoryIdentifier ->
                    val encoded = try {
                        java.net.URLEncoder.encode(categoryIdentifier, "UTF-8")
                    } catch (e: Exception) {
                        categoryIdentifier
                    }
                    navController.navigate("category/$encoded")
                },
                onNavigateToCalculator = { route ->
                    navController.navigate(route)
                },
                onNavigateToFavorites = {
                    navController.navigate("favorites")
                },
                onNavigateToNotebook = {
                    navController.navigate("notebook")
                },
                onNavigateToWorkflow = {
                    navController.navigate("project_workflow")
                },
                onNavigateToEmergency = {
                    navController.navigate("emergency_first_aid")
                },
                onNavigateToLabCalculator = {
                    navController.navigate("lab_calculator")
                },
                onNavigateToSearch = {
                    navController.navigate("search_tools")
                },
                onNavigateToSettings = {
                    navController.navigate("settings")
                }
            )
        }

        composable("settings") {
            val viewModel: SettingsViewModel = viewModel()
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("education") {
            val educationViewModel: com.example.ui.education.EducationViewModel = viewModel()
            com.example.ui.education.EducationScreen(
                viewModel = educationViewModel,
                onBack = { navController.navigateUp() },
                onSelectCourse = { courseId ->
                    navController.navigate("education/course/$courseId")
                }
            )
        }

        composable(
            route = "education/course/{courseId}",
            arguments = listOf(
                navArgument("courseId") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val courseId = backStackEntry.arguments?.getString("courseId").orEmpty()
            val educationViewModel: com.example.ui.education.EducationViewModel = viewModel()
            com.example.ui.education.CourseDetailScreen(
                courseId = courseId,
                viewModel = educationViewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("search_tools") {
            com.example.ui.dashboard.ToolSearchScreen(
                dashboardViewModel = dashboardViewModel,
                onNavigateToTool = { route -> navController.navigate(route) },
                onBack = { navController.navigateUp() }
            )
        }

        composable("search") {
            com.example.ui.dashboard.ToolSearchScreen(
                dashboardViewModel = dashboardViewModel,
                onNavigateToTool = { route -> navController.navigate(route) },
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("smart_tape") {
            SavedLabCalculationsArchiveScreen(
                onBack = { navController.navigateUp() },
                onNewTape = { navController.navigate("lab_tape_detail/new") },
                onOpenTape = { tapeId -> navController.navigate("lab_tape_detail/$tapeId") }
            )
        }

        composable("lab_calculator") {
            SavedLabCalculationsArchiveScreen(
                onBack = { navController.navigateUp() },
                onNewTape = { navController.navigate("lab_tape_detail/new") },
                onOpenTape = { tapeId -> navController.navigate("lab_tape_detail/$tapeId") }
            )
        }

        composable("calc_archive") {
            SavedLabCalculationsArchiveScreen(
                onBack = { navController.navigateUp() },
                onNewTape = { navController.navigate("lab_tape_detail/new") },
                onOpenTape = { tapeId -> navController.navigate("lab_tape_detail/$tapeId") }
            )
        }

        composable(
            route = "lab_tape_detail/{tapeId}?stepLabel={stepLabel}&formula={formula}&toolName={toolName}&paramsJson={paramsJson}&finalResult={finalResult}",
            arguments = listOf(
                navArgument("tapeId") {
                    type = NavType.StringType
                    defaultValue = "new"
                },
                navArgument("stepLabel") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("formula") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("toolName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("paramsJson") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("finalResult") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val tapeId = backStackEntry.arguments?.getString("tapeId")
            val stepLabel = backStackEntry.arguments?.getString("stepLabel")
            val formula = backStackEntry.arguments?.getString("formula")
            val toolName = backStackEntry.arguments?.getString("toolName")
            val paramsJson = backStackEntry.arguments?.getString("paramsJson")
            val finalResult = backStackEntry.arguments?.getString("finalResult")
            val viewModel: SmartTapeViewModel = viewModel(
                viewModelStoreOwner = backStackEntry,
                factory = SmartTapeViewModel.Factory(
                    application = androidx.compose.ui.platform.LocalContext.current.applicationContext as Application,
                    savedStateHandle = backStackEntry.savedStateHandle
                )
            )
            SmartLabTapeScreen(
                tapeId = tapeId,
                stepLabel = stepLabel,
                formula = formula,
                toolName = toolName,
                paramsJson = paramsJson,
                finalResult = finalResult,
                viewModel = viewModel,
                navController = navController,
                onNavigateToTool = { route ->
                    try {
                        navController.navigate(route)
                    } catch (e: Exception) {
                        navController.navigate(route.substringBefore("?"))
                    }
                },
                savedStateHandle = backStackEntry.savedStateHandle,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "smart_lab_tape_calculator?tapeId={tapeId}",
            arguments = listOf(
                navArgument("tapeId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val tapeId = backStackEntry.arguments?.getString("tapeId")
            SmartLabTapeScreen(
                tapeId = tapeId,
                navController = navController,
                onNavigateToTool = { route ->
                    try {
                        navController.navigate(route)
                    } catch (e: Exception) {
                        navController.navigate(route.substringBefore("?"))
                    }
                },
                savedStateHandle = backStackEntry.savedStateHandle,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "smart_tape_calculator?tapeId={tapeId}",
            arguments = listOf(
                navArgument("tapeId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val tapeId = backStackEntry.arguments?.getString("tapeId")
            SmartLabTapeScreen(
                tapeId = tapeId,
                navController = navController,
                onNavigateToTool = { route ->
                    try {
                        navController.navigate(route)
                    } catch (e: Exception) {
                        navController.navigate(route.substringBefore("?"))
                    }
                },
                savedStateHandle = backStackEntry.savedStateHandle,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "smart_lab_tape_calculator/{tapeId}",
            arguments = listOf(
                navArgument("tapeId") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val tapeId = backStackEntry.arguments?.getString("tapeId")
            SmartLabTapeScreen(
                tapeId = tapeId,
                navController = navController,
                onNavigateToTool = { route -> navController.navigate(route) },
                savedStateHandle = backStackEntry.savedStateHandle,
                onBack = { navController.popBackStack() }
            )
        }
        
        composable("favorites") {
            com.example.ui.dashboard.FavoritesScreen(
                dashboardViewModel = dashboardViewModel,
                onNavigateToCalculator = { route -> navController.navigate(route) },
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("notebook") {
            val viewModel: com.example.ui.notebook.LabNotebookViewModel = viewModel()
            com.example.ui.notebook.NoteListScreen(
                viewModel = viewModel,
                onNavigateToEditor = { noteId ->
                    navController.navigate("notebook_edit/$noteId")
                },
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            "notebook_edit/{noteId}",
            arguments = listOf(navArgument("noteId") { type = NavType.IntType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getInt("noteId") ?: -1
            val viewModel: com.example.ui.notebook.LabNotebookViewModel = viewModel()
            com.example.ui.notebook.LabNotebookScreen(
                noteId = noteId,
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                navController = navController
            )
        }

        composable("note_editor") {
            val viewModel: com.example.ui.notebook.LabNotebookViewModel = viewModel()
            com.example.ui.notebook.NoteEditorScreen(
                noteId = -1,
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                navController = navController
            )
        }

        composable(
            "note_editor/{noteId}",
            arguments = listOf(navArgument("noteId") { type = NavType.IntType })
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getInt("noteId") ?: -1
            val viewModel: com.example.ui.notebook.LabNotebookViewModel = viewModel()
            com.example.ui.notebook.NoteEditorScreen(
                noteId = noteId,
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                navController = navController
            )
        }
        
        composable("periodic_table") {
            val viewModel: PeriodicTableViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            PeriodicTableScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("stopwatch") {
            val viewModel: StopwatchViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            StopwatchScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("multitimer") {
            val viewModel: LabTimerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            LabTimerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("nfpa_704") {
            Nfpa704Screen(onBack = { navController.navigateUp() })
        }
        
        composable("chemical_incompatibility") {
            ChemicalIncompatibilityScreen(onBack = { navController.navigateUp() })
        }
        
        composable("emergency_first_aid") {
            val viewModel: com.example.ui.safety.emergency.EmergencyFirstAidViewModel = viewModel()
            com.example.ui.safety.emergency.EmergencyFirstAidScreen(viewModel = viewModel, onBack = { navController.navigateUp() })
        }
        
        composable("ghs_symbols") {
            GhsHazardSymbolsScreen(onBack = { navController.navigateUp() })
        }
        
        composable("labware_cleaning_guide") { CleaningGuideScreen(onBack = { navController.navigateUp() }) }
        composable("offline_sds") {
            val viewModel: OfflineSdsViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            OfflineSdsScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            "category/{categoryName}",
            arguments = listOf(navArgument("categoryName") { type = NavType.StringType })
        ) { backStackEntry ->
            val raw = backStackEntry.arguments?.getString("categoryName") ?: ""
            val categoryName = try {
                java.net.URLDecoder.decode(raw, "UTF-8")
            } catch (e: Exception) {
                raw
            }
            CategoryListScreen(
                categoryName = categoryName,
                dashboardViewModel = dashboardViewModel,
                onNavigate = { route -> navController.navigate(route) },
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            route = "solubility_predictor?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            SolubilityPredictorScreen(onBack = { navController.navigateUp() })
        }
        composable(
            route = "salt_dissolution?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: SaltDissolutionViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            SaltDissolutionScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }

        composable(
            route = "target_ph_adjuster?isBuffered={isBuffered}&bufferName={bufferName}&pKa={pKa}&initialPh={initialPh}&bufferMolarity={bufferMolarity}&initialVolumeMl={initialVolumeMl}&importMode={importMode}",
            arguments = listOf(
                navArgument("isBuffered") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("bufferName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("pKa") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("initialPh") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("bufferMolarity") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("initialVolumeMl") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val isBuffered = backStackEntry.arguments?.getBoolean("isBuffered") ?: false
            val rawName = backStackEntry.arguments?.getString("bufferName")
            val bufferName = rawName?.let {
                try {
                    java.net.URLDecoder.decode(it, "UTF-8")
                } catch (e: Exception) {
                    it
                }
            }
            val pKa = backStackEntry.arguments?.getString("pKa")?.toDoubleOrNull()
            val initialPh = backStackEntry.arguments?.getString("initialPh")?.toDoubleOrNull()
            val bufferMolarity = backStackEntry.arguments?.getString("bufferMolarity")?.toDoubleOrNull()
            val initialVolumeMl = backStackEntry.arguments?.getString("initialVolumeMl")?.toDoubleOrNull()
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false

            val viewModel: TargetPhAdjusterViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            androidx.compose.runtime.LaunchedEffect(isBuffered, bufferName, pKa, initialPh, bufferMolarity, initialVolumeMl) {
                if (isBuffered) {
                    viewModel.setFromNavigation(
                        isBuffered = true,
                        bufferName = bufferName,
                        pKa = pKa,
                        initialPh = initialPh,
                        bufferMolarity = bufferMolarity,
                        initialVolumeMl = initialVolumeMl
                    )
                }
            }

            TargetPhAdjusterScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable("target_ph_adjuster") {
            val viewModel: TargetPhAdjusterViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            TargetPhAdjusterScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable(
            route = "molarity?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: MolarityViewModel = viewModel()
            MolarityCalculatorScreen(
                viewModel = viewModel,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onSendToTape = { stepLabel, formula ->
                    val resolvedUnit = com.example.ui.calculators.labtape.resolveTapeUnit(null, stepLabel)
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.navigate("smart_lab_tape_calculator")
                    }
                }
            )
        }

        composable(
            route = "molarity_calculator?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: MolarityViewModel = viewModel()
            MolarityCalculatorScreen(
                viewModel = viewModel,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onSendToTape = { stepLabel, formula ->
                    val resolvedUnit = com.example.ui.calculators.labtape.resolveTapeUnit(null, stepLabel)
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.navigate("smart_lab_tape_calculator")
                    }
                }
            )
        }
        
        composable(
            route = "solution_dilution?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: DilutionViewModel = viewModel()
            DilutionCalculatorScreen(
                viewModel = viewModel,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onSendToTape = { stepLabel, formula ->
                    val resolvedUnit = com.example.ui.calculators.labtape.resolveTapeUnit(null, stepLabel)
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.navigate("smart_lab_tape_calculator")
                    }
                }
            )
        }

        composable(
            route = "dilution_calculator?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: DilutionViewModel = viewModel()
            DilutionCalculatorScreen(
                viewModel = viewModel,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onSendToTape = { stepLabel, formula ->
                    val resolvedUnit = com.example.ui.calculators.labtape.resolveTapeUnit(null, stepLabel)
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.navigate("smart_lab_tape_calculator")
                    }
                }
            )
        }

        composable(
            route = "species_concentration?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            com.example.ui.calculators.speciesconcentration.SpeciesConcentrationScreen(
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "serial_dilution?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: SerialDilutionViewModel = viewModel()
            SerialDilutionCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "concentration?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: ConcentrationViewModel = viewModel()
            ConcentrationCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "titration?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: TitrationViewModel = viewModel()
            TitrationCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "molar_mass_gas?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: MolarMassGasViewModel = viewModel()
            MolarMassGasCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController,
                onOpenNotebook = { navController.navigate("notebook") }
            )
        }
        
        composable(
            route = "molar_mass?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: MolarMassViewModel = viewModel()
            MolarMassCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController,
                onSendToTape = { stepLabel, formula ->
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", "g/mol")
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", "g/mol")
                        navController.navigate("smart_lab_tape_calculator")
                    }
                },
                onOpenMolSketch = {
                    navController.navigate("structure_analyzer?importMode=false&pickerMode=true")
                }
            )
        }
        
        composable(
            route = "universal_stoichiometry?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: UniversalStoichiometryViewModel = viewModel()
            UniversalStoichiometryScreen(
                viewModel = viewModel,
                dashboardViewModel = dashboardViewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController,
                onSendToTape = { stepLabel, formula ->
                    val resolvedUnit = com.example.ui.calculators.labtape.resolveTapeUnit(null, stepLabel)
                    if (navController.previousBackStackEntry != null) {
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.previousBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.popBackStack()
                    } else {
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedFormula", formula)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedLabel", stepLabel)
                        navController.currentBackStackEntry?.savedStateHandle?.set("importedUnit", resolvedUnit)
                        navController.navigate("smart_lab_tape_calculator")
                    }
                }
            )
        }

        composable("grams_moles") {
            val viewModel: UniversalStoichiometryViewModel = viewModel()
            UniversalStoichiometryScreen(
                viewModel = viewModel,
                dashboardViewModel = dashboardViewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("moles_atoms") {
            val viewModel: UniversalStoichiometryViewModel = viewModel()
            UniversalStoichiometryScreen(
                viewModel = viewModel,
                dashboardViewModel = dashboardViewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            route = "normality?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: NormalityViewModel = viewModel()
            NormalityCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "molality?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: MolalityViewModel = viewModel()
            MolalityCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "ppm_molarity?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: PpmToMolarityViewModel = viewModel()
            PpmToMolarityCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        // Stubs for other calculators
        composable(
            route = "structure_analyzer?importMode={importMode}&pickerMode={pickerMode}&synthesisPickerMode={synthesisPickerMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("pickerMode") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("synthesisPickerMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val pickerMode = backStackEntry.arguments?.getBoolean("pickerMode") ?: false
            val synthesisPickerMode = backStackEntry.arguments?.getBoolean("synthesisPickerMode") ?: false
            val viewModel: StructureAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            StructureAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                pickerMode = pickerMode,
                onFormulaPicked = { navController.popBackStack() },
                onSendToMolarMass = { navController.navigate("molar_mass?importMode=false") },
                synthesisPickerMode = synthesisPickerMode,
                onSendToSynthesis = { navController.navigate("synthesis_explorer") }
            )
        }
        composable("jsme") {
            val viewModel: StructureAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            StructureAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onSendToMolarMass = { navController.navigate("molar_mass?importMode=false") },
                onSendToSynthesis = { navController.navigate("synthesis_explorer") }
            )
        }

        composable("heteroatom_nmr_analyzer") {
            val viewModel: HeteroatomNmrViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            HeteroatomNmrScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("carbon_nmr_analyzer") {
            val viewModel: CarbonNmrAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            CarbonNmrAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("nmr_analyzer") {
            val viewModel: NmrAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            NmrAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("raman_analyzer") {
            val viewModel: RamanAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            RamanAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("ir_lookup") {
            val viewModel: IrLookupViewModel = viewModel()
            IrLookupScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            route = "buffer_ph?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            BufferLibraryScreen(
                importMode = importMode,
                onNavigateToCalculator = { bufferId -> 
                    navController.navigate("buffer_calculator/$bufferId?importMode=$importMode")
                },
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("solvent_miscibility") {
            val viewModel: SolventViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            SolventScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("eds_analyzer") {
            val viewModel: com.example.ui.calculators.eds.EdsViewModel = viewModel()
            com.example.ui.calculators.eds.EdsAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable("material_analysis") {
            val viewModel: com.example.ui.calculators.materialanalysis.MaterialAnalysisViewModel = viewModel()
            com.example.ui.calculators.materialanalysis.MaterialAnalysisScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            "buffer_calculator/{bufferId}?importMode={importMode}",
            arguments = listOf(
                navArgument("bufferId") { type = NavType.StringType },
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val bufferId = backStackEntry.arguments?.getString("bufferId") ?: ""
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: BufferViewModel = viewModel()
            BufferCalculatorScreen(
                bufferId = bufferId,
                viewModel = viewModel,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onNavigateToPhAdjuster = { isBuffered, bufferName, pKa, initialPh, bufferMolarity, initialVolumeMl ->
                    val encodedName = try {
                        java.net.URLEncoder.encode(bufferName, "UTF-8")
                    } catch (e: Exception) {
                        bufferName
                    }
                    navController.navigate("target_ph_adjuster?isBuffered=$isBuffered&bufferName=$encodedName&pKa=$pKa&initialPh=$initialPh&bufferMolarity=$bufferMolarity&initialVolumeMl=$initialVolumeMl&importMode=$importMode")
                }
            )
        }
        
        composable("yield") {
            val viewModel: com.example.ui.calculators.percentyield.PercentYieldViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.percentyield.PercentYieldCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                initialTab = "theoretical",
                navController = navController
            )
        }
        composable(
            route = "percent_yield?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.percentyield.PercentYieldViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.percentyield.PercentYieldCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                initialTab = "all",
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "limiting_reactant?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.percentyield.PercentYieldViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.percentyield.PercentYieldCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                initialTab = "limiting",
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "/reactions/ton-tof?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.tontof.TonTofViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.tontof.TonTofCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "ton_tof?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.tontof.TonTofViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.tontof.TonTofCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "ph_h_ion?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.ph.PHViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.ph.PHCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "pka?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: com.example.ui.calculators.pka.PKaViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.example.ui.calculators.pka.PKaCalculatorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable("osmotic_pressure") {
            val viewModel: ColligativePropertiesViewModel = viewModel()
            ColligativePropertiesScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable(
            route = "chemical_kinetics?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            KineticExperimentsListScreen(
                viewModel = kineticExperimentsViewModel,
                importMode = importMode,
                onBack = { navController.navigateUp() },
                onOpenExperiment = { experiment ->
                    navController.navigate("chemical_kinetics/fitter/${experiment.id}?importMode=$importMode")
                }
            )
        }
        composable(
            route = "chemical_kinetics/fitter/{experimentId}?importMode={importMode}",
            arguments = listOf(
                navArgument("experimentId") {
                    type = NavType.StringType
                },
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val experimentId = backStackEntry.arguments?.getString("experimentId").orEmpty()
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            KineticsModelFitterScreen(
                viewModel = kineticExperimentsViewModel,
                experimentId = experimentId,
                importMode = importMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onOpenArrhenius = { navController.navigate("arrhenius_activation_energy") }
            )
        }
        composable("arrhenius_activation_energy") {
            val viewModel: ArrheniusViewModel = viewModel()
            ArrheniusScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenEyring = { navController.navigate(ROUTE_EYRING_POLANYI) },
                onOpenKissinger = { navController.navigate(ROUTE_KISSINGER_THERMAL) }
            )
        }
        composable(ROUTE_EYRING_POLANYI) {
            val viewModel: EyringViewModel = viewModel()
            EyringScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onSendToArrhenius = { navController.navigate("arrhenius_activation_energy") }
            )
        }
        composable(ROUTE_KISSINGER_THERMAL) {
            val viewModel: KissingerViewModel = viewModel()
            KissingerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onUseEaInArrhenius = { navController.navigate("arrhenius_activation_energy") }
            )
        }
        composable(ROUTE_KINETIC_SHELF_LIFE) {
            val viewModel: ShelfLifeViewModel = viewModel()
            ShelfLifeScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable(
            route = "thermodynamics?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: ThermodynamicsViewModel = viewModel()
            ThermodynamicsScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "colligative_properties?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: ColligativePropertiesViewModel = viewModel()
            ColligativePropertiesScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "electrochemistry?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: ElectrochemistryViewModel = viewModel()
            ElectrochemistryScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "real_gases?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: RealGasesViewModel = viewModel()
            RealGasesScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "beer_lambert?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: BeerLambertViewModel = viewModel()
            BeerLambertScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        composable(
            route = "unit_converter?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val importMode = backStackEntry.arguments?.getBoolean("importMode") ?: false
            val viewModel: UnitConverterViewModel = viewModel()
            UnitConverterScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                importMode = importMode,
                navController = navController
            )
        }
        
        composable(
            route = "color_meter?target={target}",
            arguments = listOf(
                navArgument("target") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val target = backStackEntry.arguments?.getString("target")
            com.example.colorimeter.ColorMeterScreen(
                onBack = { navController.navigateUp() },
                captureTarget = target,
                onColorSelected = { hex, targetSlot ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("captured_color_hex", hex)
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("capture_target", targetSlot)
                    navController.popBackStack()
                }
            )
        }

        composable("color_difference") {
            com.example.colorimeter.difference.ColorDifferenceScreen(
                onBack = { navController.navigateUp() },
                onNavigateToColorimeter = { targetSlot ->
                    navController.navigate("color_meter?target=$targetSlot")
                },
                navController = navController
            )
        }
        composable("lux_meter") {
            com.example.ui.calculators.luxmeter.LuxMeterScreen(
                onBack = { navController.navigateUp() }
            )
        }

        composable("timelapse") {
            com.example.timelapse.ui.TimelapseScreen(
                onBack = { navController.navigateUp() }
            )
        }
        
                
        composable("chemical_databases") {
            val viewModel: ChemicalDatabasesViewModel = viewModel()
            ChemicalDatabasesScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }

        composable("my_materials") {
            com.example.ui.materials.MyMaterialsScreen(
                onBack = { navController.navigateUp() }
            )
        }

        composable(
            route = "reference_center?selectionMode={selectionMode}",
            arguments = listOf(
                navArgument("selectionMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val selectionMode = backStackEntry.arguments?.getBoolean("selectionMode") ?: false
            com.example.ui.references.ScientificReferenceScreen(
                selectionMode = selectionMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onNavigateToPublisherSearch = { navController.navigate("online_publisher_search") }
            )
        }

        composable(
            route = "scientific_reference_center?selectionMode={selectionMode}",
            arguments = listOf(
                navArgument("selectionMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val selectionMode = backStackEntry.arguments?.getBoolean("selectionMode") ?: false
            com.example.ui.references.ScientificReferenceScreen(
                selectionMode = selectionMode,
                navController = navController,
                onBack = { navController.navigateUp() },
                onNavigateToPublisherSearch = { navController.navigate("online_publisher_search") }
            )
        }

        composable("online_publisher_search") {
            com.example.ui.references.PublisherSearchScreen(
                onBack = { navController.navigateUp() }
            )
        }

        
        composable(
            route = "chemical_equation_balancer?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            val viewModel: ChemicalEquationBalancerViewModel = viewModel()
            ChemicalEquationBalancerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onSendToPercentYield = { navController.navigate("percent_yield") }
            )
        }

        composable("reagent_selector_screen") {
            val viewModel: ReagentSelectorViewModel = viewModel()
            ReagentSelectorScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenNotebook = { navController.navigate("notebook") },
                onOpenSynthesisExplorer = { navController.navigate("synthesis_explorer") }
            )
        }

        composable("synthesis_explorer") {
            val viewModel: SynthesisExplorerViewModel = viewModel()
            SynthesisExplorerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onDrawInMolSketch = {
                    navController.navigate("structure_analyzer?importMode=false&pickerMode=false&synthesisPickerMode=true")
                },
                onJumpToReagentsTab = {
                    val popped = navController.popBackStack("reagent_selector_screen", inclusive = false)
                    if (!popped) navController.navigate("reagent_selector_screen")
                }
            )
        }

        composable("smart_synthesis_predictor") {
            SmartSynthesisPredictorScreen(
                reagents = ReagentRepository.allReagents,
                onBack = { navController.navigateUp() }
            )
        }

        composable("project_workflow") {
            WorkflowListScreen(
                onOpenProject = { projectId ->
                    navController.navigate("workflow_editor/$projectId")
                }
            )
        }
        
        composable(
            "workflow_editor/{projectId}",
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
            WorkflowMindMapScreen(
                projectId = projectId,
                onBack = { navController.navigateUp() }
            )
        }
        composable("audio_logger") {
            DualVoiceLoggerScreen(onBack = { navController.navigateUp() })
        }
        composable("digital_ruler") {
            com.example.ui.calculators.ruler.DigitalRulerScreen(
                onBack = { navController.navigateUp() },
                initialAutoMeasure = false
            )
        }
        composable("nanoparticle_analyzer") {
            com.example.ui.calculators.ruler.DigitalRulerScreen(
                onBack = { navController.navigateUp() },
                initialAutoMeasure = true
            )
        }
        composable(
            route = "chem_sketch?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            com.example.ui.chemschem.ChemSchematicScreen(
                onBack = { navController.navigateUp() }
            )
        }
        composable("chemsketch") {
            com.example.ui.chemschem.ChemSchematicScreen(
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            route = "calibration_curve?importMode={importMode}",
            arguments = listOf(
                navArgument("importMode") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            val viewModel: CalibrationViewModel = viewModel()
            com.example.ui.calculators.calibration.SavedCalibrationsArchiveScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onNewCalibration = {
                    navController.navigate("calibration_detail/new")
                },
                onLoadSession = { session ->
                    navController.navigate("calibration_detail/${session.id}")
                }
            )
        }
        composable("calibration_archive") {
            val viewModel: CalibrationViewModel = viewModel()
            com.example.ui.calculators.calibration.SavedCalibrationsArchiveScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onNewCalibration = {
                    navController.navigate("calibration_detail/new")
                },
                onLoadSession = { session ->
                    navController.navigate("calibration_detail/${session.id}")
                }
            )
        }
        composable(
            route = "calibration_detail/{sessionId}",
            arguments = listOf(
                navArgument("sessionId") {
                    type = NavType.StringType
                    defaultValue = "new"
                }
            )
        ) {
            val viewModel: CalibrationViewModel = viewModel()
            CalibrationScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToArchive = { navController.popBackStack() }
            )
        }
        composable("lab_calc_sheet") {
            val viewModel: com.example.ui.calculators.sheet.LabCalcSheetViewModel = viewModel()
            com.example.ui.calculators.sheet.SavedLabSheetsArchiveScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onNewSheet = {
                    navController.navigate("lab_sheet_detail/new")
                },
                onLoadSheet = { session ->
                    navController.navigate("lab_sheet_detail/${session.id}")
                }
            )
        }
        composable("lab_sheet_archive") {
            val viewModel: com.example.ui.calculators.sheet.LabCalcSheetViewModel = viewModel()
            com.example.ui.calculators.sheet.SavedLabSheetsArchiveScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onNewSheet = {
                    navController.navigate("lab_sheet_detail/new")
                },
                onLoadSheet = { session ->
                    navController.navigate("lab_sheet_detail/${session.id}")
                }
            )
        }
        composable(
            route = "lab_sheet_detail/{sheetId}",
            arguments = listOf(
                navArgument("sheetId") {
                    type = NavType.StringType
                    defaultValue = "new"
                }
            )
        ) {
            val viewModel: com.example.ui.calculators.sheet.LabCalcSheetViewModel = viewModel()
            com.example.ui.calculators.sheet.LabCalcSheetScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable("ph_strip_analyzer") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val viewModel: PhAnalyzerViewModel = viewModel(factory = com.example.ui.calculators.phstrip.PhAnalyzerViewModelFactory(context.applicationContext as android.app.Application))
            PhStripScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("ph_strip_calibration") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val viewModel: PhAnalyzerViewModel = viewModel(factory = com.example.ui.calculators.phstrip.PhAnalyzerViewModelFactory(context.applicationContext as android.app.Application))
            InteractiveCalibrationScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("tlc_analyzer") {
            val context = androidx.compose.ui.platform.LocalContext.current
            val viewModel: com.example.ui.calculators.tlc.TlcAnalyzerViewModel = viewModel(
                factory = com.example.ui.calculators.tlc.TlcAnalyzerViewModelFactory(
                    context.applicationContext as android.app.Application
                )
            )
            com.example.ui.calculators.tlc.TlcAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("lab_pomodoro") {
            val viewModel: LabPomodoroViewModel = viewModel()
            LabPomodoroScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("caffeine_hydration") {
            val viewModel: CaffeineHydrationViewModel = viewModel()
            CaffeineHydrationScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("ergonomics_stretch") {
            val viewModel: ErgonomicsCoachViewModel = viewModel()
            ErgonomicsCoachScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("ambient_soundscapes") {
            val viewModel: SoundscapesViewModel = viewModel()
            SoundscapesScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("lab_flow") {
            val viewModel: LabFlowViewModel = viewModel()
            LabFlowScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("cipher_lab") {
            val viewModel: CipherLabViewModel = viewModel()
            CipherLabScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("lab-timeline-scheduler") {
            val viewModel: com.example.ui.wellness.timeline.LabTimelineViewModel = viewModel()
            com.example.ui.wellness.timeline.LabTimelineScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("lab_timeline_scheduler") {
            val viewModel: com.example.ui.wellness.timeline.LabTimelineViewModel = viewModel()
            com.example.ui.wellness.timeline.LabTimelineScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("research_time_tracker") {
            val viewModel: com.example.ui.wellness.timetracker.TimeTrackerViewModel = viewModel()
            com.example.ui.wellness.timetracker.TimeTrackerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("time_tracker") {
            val viewModel: com.example.ui.wellness.timetracker.TimeTrackerViewModel = viewModel()
            com.example.ui.wellness.timetracker.TimeTrackerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("prelab_sheets") {
            val viewModel: com.example.ui.prelab.PreLabViewModel = viewModel()
            com.example.ui.prelab.ui.PreLabSheetsListScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onCreateNew = { navController.navigate("prelab_designer") },
                onCreateFromTemplate = { navController.navigate("prelab_designer_template") },
                onOpenSheet = { sheetId ->
                    navController.navigate("prelab_designer/$sheetId")
                }
            )
        }
        composable("prelab_designer") {
            val viewModel: com.example.ui.prelab.PreLabViewModel = viewModel()
            val didInit = androidx.compose.runtime.saveable.rememberSaveable {
                androidx.compose.runtime.mutableStateOf(false)
            }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (!didInit.value) {
                    viewModel.createNewSheet()
                    didInit.value = true
                }
            }
            com.example.ui.prelab.ui.PreLabDesignerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onDrawInMolSketch = { navController.navigate("structure_analyzer_prelab") },
                onBuildInLabSetup = { navController.navigate("chem_sketch_prelab") }
            )
        }
        composable("prelab_designer_template") {
            val viewModel: com.example.ui.prelab.PreLabViewModel = viewModel()
            val didInit = androidx.compose.runtime.saveable.rememberSaveable {
                androidx.compose.runtime.mutableStateOf(false)
            }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (!didInit.value) {
                    viewModel.createNewSheet(title = "Standard Synthesis")
                    viewModel.applyStandardSynthesisTemplate("Standard Synthesis")
                    didInit.value = true
                }
            }
            com.example.ui.prelab.ui.PreLabDesignerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onDrawInMolSketch = { navController.navigate("structure_analyzer_prelab") },
                onBuildInLabSetup = { navController.navigate("chem_sketch_prelab") }
            )
        }
        composable(
            route = "prelab_designer/{sheetId}",
            arguments = listOf(
                androidx.navigation.navArgument("sheetId") {
                    type = androidx.navigation.NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sheetId = backStackEntry.arguments?.getString("sheetId")
            val viewModel: com.example.ui.prelab.PreLabViewModel = viewModel()
            val loadedSheetId = androidx.compose.runtime.saveable.rememberSaveable {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }
            androidx.compose.runtime.LaunchedEffect(sheetId) {
                if (!sheetId.isNullOrBlank() && loadedSheetId.value != sheetId) {
                    viewModel.loadSheet(sheetId)
                    loadedSheetId.value = sheetId
                }
            }
            com.example.ui.prelab.ui.PreLabDesignerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onDrawInMolSketch = { navController.navigate("structure_analyzer_prelab") },
                onBuildInLabSetup = { navController.navigate("chem_sketch_prelab") }
            )
        }
        composable("structure_analyzer_prelab") {
            val viewModel: StructureAnalyzerViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            StructureAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onInsertToPreLab = { imageFilePath, label ->
                    com.example.ui.prelab.bridge.PreLabInsertBridge.publishResult(
                        imageFilePath = imageFilePath,
                        label = label,
                        sourceType = com.example.ui.prelab.data.PreLabImageSource.MOLSKETCH
                    )
                    navController.popBackStack()
                }
            )
        }
        composable("chem_sketch_prelab") {
            com.example.ui.chemschem.ChemSchematicScreen(
                onBack = { navController.navigateUp() },
                onInsertToPreLab = { imageFilePath, label ->
                    com.example.ui.prelab.bridge.PreLabInsertBridge.publishResult(
                        imageFilePath = imageFilePath,
                        label = label,
                        sourceType = com.example.ui.prelab.data.PreLabImageSource.LABSETUP
                    )
                    navController.popBackStack()
                }
            )
        }
        composable("adsorption_release_lab") {
            val viewModel: com.example.ui.calculators.adsorption.AdsorptionReleaseViewModel = viewModel()
            com.example.ui.calculators.adsorption.AdsorptionReleaseLabScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenLabSheet = { sheetId ->
                    navController.navigate("lab_sheet_detail/$sheetId")
                }
            )
        }
        composable("uv_vis_band_gap") {
            val viewModel: com.example.ui.calculators.uvvis.UvVisBandGapViewModel = viewModel()
            com.example.ui.calculators.uvvis.UvVisBandGapScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("xrd_phase_analyzer") {
            val viewModel: com.example.ui.calculators.xrd.XrdViewModel = viewModel()
            com.example.ui.calculators.xrd.XrdPhaseAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("tga_dtg_analyzer") {
            val viewModel: com.example.ui.calculators.tga.TgaDtgViewModel = viewModel()
            com.example.ui.calculators.tga.TgaDtgAnalyzerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenThermalKinetics = { navController.navigate(ROUTE_KISSINGER_THERMAL) }
            )
        }
        composable("voltammetry_digitizer") {
            val viewModel: com.example.ui.calculators.voltammetry.VoltammetryViewModel = viewModel()
            com.example.ui.calculators.voltammetry.VoltammetryDigitizerScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenRefElectrodes = { navController.navigate("electrochemistry?importMode=true") }
            )
        }
        composable("adsorption_isotherms") {
            val viewModel: com.example.ui.calculators.isotherms.IsothermViewModel = viewModel()
            com.example.ui.calculators.isotherms.IsothermFitterScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenVanTHoff = { navController.navigate("thermodynamics?importMode=true") }
            )
        }
        composable("enzyme_kinetics") {
            val viewModel: com.example.ui.calculators.enzyme.EnzymeKineticsViewModel = viewModel()
            com.example.ui.calculators.enzyme.EnzymeKineticsScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
        composable("calorimetry_reaction_heat") {
            val viewModel: com.example.ui.calculators.calorimetry.CalorimetryViewModel = viewModel()
            com.example.ui.calculators.calorimetry.CalorimetryScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() },
                onOpenGibbs = { navController.navigate("thermodynamics") }
            )
        }
        composable("ionic_strength_conductivity") {
            val viewModel: com.example.ui.calculators.ionic.IonicViewModel = viewModel()
            com.example.ui.calculators.ionic.IonicStrengthScreen(
                viewModel = viewModel,
                onBack = { navController.navigateUp() }
            )
        }
    }
}

        // Lab Hunt: The 1 mL Micro-Beaker Non-Intrusive Easter Egg Overlay
        if (!beakerState.isCollectedToday && currentRoute != null && currentRoute.startsWith(beakerState.activeAnchor.route)) {
            MicroBeakerOverlay(
                anchor = beakerState.activeAnchor,
                onCollect = { beakerManager.collectBeaker() }
            )
        }

        // Interactive Discovery & Reward Sequence Modal
        if (beakerState.showRewardModal) {
            MicroBeakerRewardDialog(
                fact = beakerState.currentFact,
                streak = beakerState.currentStreak,
                totalCollected = beakerState.totalCollected,
                onDismiss = { beakerManager.dismissRewardModal() }
            )
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceholderScreen(title: String, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text("Coming Soon...", style = MaterialTheme.typography.headlineMedium)
        }
    }
}
