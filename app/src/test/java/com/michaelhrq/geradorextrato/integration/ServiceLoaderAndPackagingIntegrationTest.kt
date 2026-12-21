package com.michaelhrq.geradorextrato.integration

import com.michaelhrq.geradorextrato.di.AppContainerFactory
import com.michaelhrq.geradorextrato.di.impl.RoomAppContainerFactory
import java.io.File
import java.util.ServiceLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testes de integração QA (#4) validando a resolução real do ServiceLoader (#2 + #3)
 * e as garantias de segurança/offline no AndroidManifest.xml.
 */
class ServiceLoaderAndPackagingIntegrationTest {

    @Test
    fun serviceLoader_resolvesRoomAppContainerFactoryInsteadOfFallback() {
        val factories = ServiceLoader.load(AppContainerFactory::class.java).toList()

        assertEquals(
            "Deve existir exatamente 1 AppContainerFactory registrada via META-INF/services",
            1,
            factories.size
        )
        assertTrue(
            "MainActivity deve resolver RoomAppContainerFactory e não cair no fallback em memória",
            factories.first() is RoomAppContainerFactory
        )
    }

    @Test
    fun serviceLoader_resourceFileContainsExactClassName() {
        val resource = javaClass.classLoader
            ?.getResource("META-INF/services/com.michaelhrq.geradorextrato.di.AppContainerFactory")
        assertNotNull("Arquivo META-INF/services deve estar presente no classpath", resource)
        val lines = resource!!.readText().lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals(listOf(RoomAppContainerFactory::class.java.name), lines)
    }

    @Test
    fun androidManifest_isStrictlyOffline_withSafeFileProviderAndWhatsAppQueries() {
        val manifestFile = locateProjectFile("src/main/AndroidManifest.xml")
        val xml = manifestFile.readText()

        assertFalse(
            "App deve ser 100% offline e não pode declarar permissão INTERNET",
            xml.contains("android.permission.INTERNET")
        )
        assertTrue(
            "android:allowBackup=\"false\" deve estar configurado para proteger dados locais",
            xml.contains("android:allowBackup=\"false\"")
        )
        assertTrue(
            "FileProvider deve estar declarado com android:exported=\"false\"",
            xml.contains("androidx.core.content.FileProvider") && xml.contains("android:exported=\"false\"")
        )
        assertTrue(
            "FileProvider deve conceder permissões de URI",
            xml.contains("android:grantUriPermissions=\"true\"")
        )
        assertTrue(
            "Tag <queries> deve declarar com.whatsapp",
            xml.contains("android:name=\"com.whatsapp\"")
        )
        assertTrue(
            "Tag <queries> deve declarar com.whatsapp.w4b (WhatsApp Business)",
            xml.contains("android:name=\"com.whatsapp.w4b\"")
        )
    }

    @Test
    fun filePathsXml_exposesOnlyPdfSubdirectories() {
        val pathsFile = locateProjectFile("src/main/res/xml/file_paths.xml")
        val xml = pathsFile.readText()

        assertTrue(xml.contains("path=\"pdfs/\""))
        assertFalse("Banco de dados nunca deve ser exposto via FileProvider", xml.contains("databases"))
        assertFalse("Raiz filesDir (path=\".\" ou \"/\") não deve ser exposta", xml.contains("path=\".\"") || xml.contains("path=\"/\""))
    }

    private fun locateProjectFile(relativeToAppModule: String): File {
        val candidates = listOf(
            File(relativeToAppModule),
            File("app", relativeToAppModule)
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Arquivo não encontrado: $relativeToAppModule (cwd=${File(".").absolutePath})")
    }
}
