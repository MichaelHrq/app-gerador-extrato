package com.michaelhrq.geradorextrato.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.michaelhrq.geradorextrato.di.AppContainer
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.navigation.AppDestination
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityFormScreen
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityFormViewModel
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityListScreen
import com.michaelhrq.geradorextrato.ui.screens.activities.ActivityListViewModel
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientFormScreen
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientFormViewModel
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientListScreen
import com.michaelhrq.geradorextrato.ui.screens.clients.ClientListViewModel
import com.michaelhrq.geradorextrato.ui.screens.confirmation.ServiceConfirmationScreen
import com.michaelhrq.geradorextrato.ui.screens.dashboard.DashboardScreen
import com.michaelhrq.geradorextrato.ui.screens.dashboard.DashboardViewModel
import com.michaelhrq.geradorextrato.ui.screens.profile.LogoStore
import com.michaelhrq.geradorextrato.ui.screens.profile.ProfileScreen
import com.michaelhrq.geradorextrato.ui.screens.profile.ProfileViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.PdfProvider
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceCreateScreen
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceDetailScreen
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceDetailViewModel
import com.michaelhrq.geradorextrato.ui.screens.service.ServiceFlowViewModel
import java.io.File

@Composable
fun AppNavHost(
    container: AppContainer,
    logoStore: LogoStore,
    pdfOutputDirectory: File,
    onOpenPdf: (File) -> Unit,
    onSharePdf: (File, ServiceRecord) -> Unit
) {
    val navController = rememberNavController()
    val pdfProvider = remember(container, pdfOutputDirectory) {
        PdfProvider(container.serviceRepository, container.servicePdfGenerator, pdfOutputDirectory)
    }

    // Compartilhado entre SERVICE_CREATE e SERVICE_CONFIRMATION no escopo da Activity.
    val serviceFlowFactory = remember(container, pdfOutputDirectory) {
        singleVmFactory {
            ServiceFlowViewModel(
                clientRepository = container.clientRepository,
                activityRepository = container.activityRepository,
                profileRepository = container.companyProfileRepository,
                serviceRepository = container.serviceRepository,
                pdfGenerator = container.servicePdfGenerator,
                pdfOutputDirectory = pdfOutputDirectory
            )
        }
    }
    val serviceFlowVm: ServiceFlowViewModel = viewModel(factory = serviceFlowFactory)

    // Transições curtas evitam manter duas telas pesadas compondo em paralelo por 700ms.
    NavHost(
        navController = navController,
        startDestination = AppDestination.DASHBOARD,
        enterTransition = { fadeIn(animationSpec = tween(150)) },
        exitTransition = { fadeOut(animationSpec = tween(100)) },
        popEnterTransition = { fadeIn(animationSpec = tween(150)) },
        popExitTransition = { fadeOut(animationSpec = tween(100)) }
    ) {
        composable(AppDestination.DASHBOARD) {
            val vm: DashboardViewModel = viewModel(
                factory = singleVmFactory {
                    DashboardViewModel(container.serviceRepository, container.companyProfileRepository, pdfProvider)
                }
            )
            DashboardScreen(
                viewModel = vm,
                onNewService = {
                    serviceFlowVm.reset()
                    navController.navigate(AppDestination.SERVICE_CREATE)
                },
                onOpenProfile = { navController.navigate(AppDestination.COMPANY_PROFILE) },
                onOpenClients = { navController.navigate(AppDestination.CLIENTS) },
                onOpenActivities = { navController.navigate(AppDestination.ACTIVITIES) },
                onOpenServiceDetail = { id ->
                    navController.navigate("services/$id")
                },
                onOpenPdf = onOpenPdf,
                onSharePdf = onSharePdf
            )
        }

        composable(AppDestination.COMPANY_PROFILE) {
            val vm: ProfileViewModel = viewModel(
                factory = singleVmFactory { ProfileViewModel(container.companyProfileRepository, logoStore) }
            )
            ProfileScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() }
            )
        }

        composable(AppDestination.CLIENTS) {
            val vm: ClientListViewModel = viewModel(
                factory = singleVmFactory { ClientListViewModel(container.clientRepository) }
            )
            ClientListScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onNewClient = { navController.navigate("clients/form?${AppDestination.ARG_CLIENT_ID}=-1") },
                onEditClient = { id -> navController.navigate("clients/form?${AppDestination.ARG_CLIENT_ID}=$id") }
            )
        }

        composable(
            route = AppDestination.CLIENT_FORM_PATTERN,
            arguments = listOf(navArgument(AppDestination.ARG_CLIENT_ID) { type = NavType.LongType; defaultValue = -1L })
        ) { entry ->
            val clientId = entry.arguments?.getLong(AppDestination.ARG_CLIENT_ID) ?: -1L
            val vm: ClientFormViewModel = viewModel(
                factory = singleVmFactory { ClientFormViewModel(container.clientRepository, clientId) }
            )
            ClientFormScreen(
                viewModel = vm,
                isEdit = clientId > 0L,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() }
            )
        }

        composable(AppDestination.ACTIVITIES) {
            val vm: ActivityListViewModel = viewModel(
                factory = singleVmFactory { ActivityListViewModel(container.activityRepository) }
            )
            ActivityListScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onNewActivity = { navController.navigate("activities/form?${AppDestination.ARG_ACTIVITY_ID}=-1") },
                onEditActivity = { id -> navController.navigate("activities/form?${AppDestination.ARG_ACTIVITY_ID}=$id") }
            )
        }

        composable(
            route = AppDestination.ACTIVITY_FORM_PATTERN,
            arguments = listOf(navArgument(AppDestination.ARG_ACTIVITY_ID) { type = NavType.LongType; defaultValue = -1L })
        ) { entry ->
            val activityId = entry.arguments?.getLong(AppDestination.ARG_ACTIVITY_ID) ?: -1L
            val vm: ActivityFormViewModel = viewModel(
                factory = singleVmFactory { ActivityFormViewModel(container.activityRepository, activityId) }
            )
            ActivityFormScreen(
                viewModel = vm,
                isEdit = activityId > 0L,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() }
            )
        }

        composable(AppDestination.SERVICE_CREATE) {
            ServiceCreateScreen(
                viewModel = serviceFlowVm,
                onBack = { navController.popBackStack() },
                onGoToProfile = { navController.navigate(AppDestination.COMPANY_PROFILE) },
                onGoToNewClient = { navController.navigate("clients/form?${AppDestination.ARG_CLIENT_ID}=-1") },
                onGoToNewActivity = { navController.navigate("activities/form?${AppDestination.ARG_ACTIVITY_ID}=-1") },
                onReview = { navController.navigate(AppDestination.SERVICE_CONFIRMATION) }
            )
        }

        composable(AppDestination.SERVICE_CONFIRMATION) {
            ServiceConfirmationScreen(
                viewModel = serviceFlowVm,
                onBack = {
                    serviceFlowVm.dismissError()
                    navController.popBackStack()
                },
                onDone = {
                    serviceFlowVm.reset()
                    navController.popBackStack(AppDestination.DASHBOARD, inclusive = false)
                },
                onOpenServiceDetail = { id ->
                    serviceFlowVm.reset()
                    navController.popBackStack(AppDestination.DASHBOARD, inclusive = false)
                    navController.navigate("services/$id")
                },
                onOpenPdf = onOpenPdf,
                onSharePdf = onSharePdf
            )
        }

        composable(
            route = AppDestination.SERVICE_DETAIL_PATTERN,
            arguments = listOf(navArgument(AppDestination.ARG_SERVICE_ID) { type = NavType.LongType })
        ) { entry ->
            val serviceId = entry.arguments?.getLong(AppDestination.ARG_SERVICE_ID) ?: -1L
            val vm: ServiceDetailViewModel = viewModel(
                factory = singleVmFactory { ServiceDetailViewModel(container.serviceRepository, pdfProvider, serviceId) }
            )
            ServiceDetailScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenPdf = onOpenPdf,
                onSharePdf = onSharePdf
            )
        }
    }
}

private inline fun <reified VM : ViewModel> singleVmFactory(crossinline creator: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }
