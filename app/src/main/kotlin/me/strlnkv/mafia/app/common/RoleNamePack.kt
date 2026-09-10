package me.strlnkv.mafia.app.common

import android.content.res.Resources
import me.strlnkv.mafia.app.R
import me.strlnkv.mafia.engine.BuiltInRoles
import me.strlnkv.mafia.engine.RoleId
import me.strlnkv.mafia.engine.RoleName

/**
 * The built-in catalogue's names, read from resources and handed to
 * [me.strlnkv.mafia.engine.RoleCatalog.builtIn] — the one place in `:app` that knows which
 * language the shipped roles speak.
 *
 * Keyed by [RoleId] and never by list position: a role added to the catalogue without an
 * entry here fails to find a name instead of silently borrowing its neighbour's. The feminine
 * key is empty in `values/` — English marks no such agreement — and `ifBlank { null }` below
 * puts the field back into the state [me.strlnkv.mafia.engine.Role.nameFeminine] already
 * describes as "nothing to fill".
 */
fun roleNamePack(res: Resources): Map<RoleId, RoleName> = with(res) {
    mapOf(
        BuiltInRoles.CIVILIAN to roleName(R.string.role_civilian_name, R.string.role_civilian_feminine),
        BuiltInRoles.SHERIFF to roleName(R.string.role_sheriff_name, R.string.role_sheriff_feminine),
        BuiltInRoles.DOCTOR to roleName(R.string.role_doctor_name, R.string.role_doctor_feminine),
        BuiltInRoles.BODYGUARD to roleName(R.string.role_bodyguard_name, R.string.role_bodyguard_feminine),
        BuiltInRoles.DEFENDER to roleName(R.string.role_defender_name, R.string.role_defender_feminine),
        BuiltInRoles.IMMORTAL to roleName(R.string.role_immortal_name, R.string.role_immortal_feminine),
        BuiltInRoles.SEER to roleName(R.string.role_seer_name, R.string.role_seer_feminine),
        BuiltInRoles.GUNMAN to roleName(R.string.role_gunman_name, R.string.role_gunman_feminine),
        BuiltInRoles.MAYOR to roleName(R.string.role_mayor_name, R.string.role_mayor_feminine),
        BuiltInRoles.JUDGE to roleName(R.string.role_judge_name, R.string.role_judge_feminine),
        BuiltInRoles.BEAUTY to roleName(R.string.role_beauty_name, R.string.role_beauty_feminine),
        BuiltInRoles.SHERIFF_SHOOTER to roleName(R.string.role_sheriff_shooter_name, R.string.role_sheriff_shooter_feminine),
        BuiltInRoles.MAFIA to roleName(R.string.role_mafia_name, R.string.role_mafia_feminine),
        BuiltInRoles.DON to roleName(R.string.role_don_name, R.string.role_don_feminine),
        BuiltInRoles.COURTESAN to roleName(R.string.role_courtesan_name, R.string.role_courtesan_feminine),
        BuiltInRoles.LAWYER to roleName(R.string.role_lawyer_name, R.string.role_lawyer_feminine),
        BuiltInRoles.GODFATHER to roleName(R.string.role_godfather_name, R.string.role_godfather_feminine),
        BuiltInRoles.SILENT to roleName(R.string.role_silent_name, R.string.role_silent_feminine),
        BuiltInRoles.THIEF to roleName(R.string.role_thief_name, R.string.role_thief_feminine),
        BuiltInRoles.LAWYER_CHECKER to roleName(R.string.role_lawyer_checker_name, R.string.role_lawyer_checker_feminine),
        BuiltInRoles.MANIAC to roleName(R.string.role_maniac_name, R.string.role_maniac_feminine),
    )
}

private fun Resources.roleName(nameRes: Int, feminineRes: Int) =
    RoleName(getString(nameRes), getString(feminineRes).ifBlank { null })
