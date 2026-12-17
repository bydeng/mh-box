package io.singbox.compose.data

internal sealed interface AppPersistenceCommand {
    data class SaveSettings(
        val settings: AppSettings,
    ) : AppPersistenceCommand

    data class SaveMihomoProfiles(
        val profiles: List<MihomoProfileSummary>,
        val selectedId: String?,
    ) : AppPersistenceCommand

    data class DeleteMihomoProfile(
        val id: String,
        val profiles: List<MihomoProfileSummary>,
        val selectedId: String?,
    ) : AppPersistenceCommand
}

internal fun AppRepository.applyPersistence(command: AppPersistenceCommand) {
    when (command) {
        is AppPersistenceCommand.SaveSettings -> saveSettings(command.settings)
        is AppPersistenceCommand.SaveMihomoProfiles ->
            saveMihomoProfiles(command.profiles, command.selectedId)
        is AppPersistenceCommand.DeleteMihomoProfile ->
            deleteMihomoProfileAtomically(
                id = command.id,
                profiles = command.profiles,
                selectedId = command.selectedId,
            )
    }
}
