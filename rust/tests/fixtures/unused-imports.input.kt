package com.example

import a.Unused
import a.Used
import b.Linked
import b.Seen
import d.component1
import d.getValue
import d.plus
import e.Gone as Alias
import e.Kept as Renamed
import e.Original as Other
import f.label
import f.name
import g.value
import h.`Ticked`
import i.Same
import j.Same
import k.Commented

/**
 * Links to [Linked].
 *
 * @see Seen
 */
@JvmInline
value class Id(val raw: Int)

// Commented
fun use(user: User, a: Money, b: Money): String {
  val (first) = Used(Renamed, Original, Ticked, Same)
  val total = a + b
  val cached by lazy { first }
  return "$label ${user.name} $total $cached"
}
