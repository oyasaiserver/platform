package io.oyasai.particles.security

import org.bukkit.permissions.Permissible

/**
 * OyasaiParticles の権限判定を一元化する。
 *
 * 上級ランク以上（LuckPerms の `group.jokyu`、上位グループへ継承される前提）は 個別ノードが未設定でもワンド・作成・編集機能を利用できる。 ただし LuckPerms
 * 等で対象ノードに明示的な拒否（`false`）が設定されている場合はそちらを優先する。
 */
object ParticlePermissions {
  const val USE = "oyasaiparticles.use"
  const val WAND = "oyasaiparticles.wand"
  const val CREATE = "oyasaiparticles.create"
  const val GIVE = "oyasaiparticles.give"
  const val HISTORY = "oyasaiparticles.history"
  const val ROLLBACK = "oyasaiparticles.rollback"
  const val ADMIN = "oyasaiparticles.admin"
  const val JOKYU_GROUP = "group.jokyu"

  fun isAdmin(sender: Permissible): Boolean = sender.hasPermission(ADMIN)

  fun canToggleVisual(sender: Permissible): Boolean = sender.hasPermission(USE)

  fun canUseEditor(sender: Permissible): Boolean {
    if (isAdmin(sender)) return true
    if (sender.isPermissionSet(WAND) && !sender.hasPermission(WAND)) return false
    return sender.hasPermission(WAND) || sender.hasPermission(JOKYU_GROUP)
  }

  fun canCreateArea(sender: Permissible): Boolean {
    if (isAdmin(sender)) return true
    if (sender.isPermissionSet(CREATE) && !sender.hasPermission(CREATE)) return false
    return sender.hasPermission(CREATE) || sender.hasPermission(JOKYU_GROUP)
  }

  fun canGive(sender: Permissible): Boolean = isAdmin(sender) || sender.hasPermission(GIVE)

  fun canViewHistory(sender: Permissible): Boolean =
      isAdmin(sender) || sender.hasPermission(HISTORY)

  fun canRollback(sender: Permissible): Boolean = isAdmin(sender) || sender.hasPermission(ROLLBACK)
}
