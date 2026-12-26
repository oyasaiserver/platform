package me.marzipan.OyasaiPets

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class PetNumberTest {
  private val owner = UUID(0, 1)
  private val other = UUID(0, 2)

  @Test
  fun startsAtOneAndSkipsOccupiedNumbersEvenWithoutAnOriginalOwner() {
    assertEquals(1, nextPetNumber(owner, emptyList()))
    assertEquals(3, nextPetNumber(owner, listOf(pet(1, null), pet(2, other), pet(12, other))))
  }

  @Test
  fun countsFromOwnMaximumAndSkipsTransfersWithoutJumpingToTheirMaximum() {
    val pets = listOf(pet(9, other), pet(4, owner), pet(2, owner), pet(5, other), pet(6, null))
    assertEquals(7, nextPetNumber(owner, pets))
    assertEquals(10, nextPetNumber(other, pets))
  }

  private fun pet(number: Int, originalOwner: UUID?) =
      PetData(
          petId = "pet-$number",
          petNumber = number,
          type = "WOLF",
          variant = null,
          customName = null,
          purchasedAt = "",
          status = PetStatus.ALIVE,
          lastLocation = null,
          deathData = null,
          stats = PetStats(),
          skillType = 0,
          skillUnlockedLevel = 0,
          foodLevel = 0,
          originalOwner = originalOwner?.toString(),
      )
}
