class Attach {
  val detached = if (viewDetails is ViewDetails.ConsumingViewWithLongName) {
    attachedParentViewGroup
  } else {
    viewRootProvider()
  }

  val attached = true

  fun unbraced() {
    verify(view).attach(
      if (viewDetails is ViewDetails.ConsumingViewWithLongNameThatGoesOnAndOn) {
        attachedParentViewGroupWithLongName
      } else {
        viewRootProviderWithLongName()
      }
    )
  }

  fun braced() {
    verify(view).attach(
      if (viewDetails is ViewDetails.ConsumingViewWithLongNameThatGoesOnAndOn) {
        attachedParentViewGroupWithLongName
      } else {
        viewRootProviderWithLongName()
      }
    )
  }

  fun fitsAfterBreak() {
    verify(view)
      .attach(if (viewDetails is ViewDetails.Consuming) attachedParentViewGroup else viewRootProvider())
  }
}

fun longStatements(outcome: Outcome) {
  if (!outcome.idempotent) {
    failures += "$label: ${file.path}: not idempotent"
  }
  if (result === NULL) {
    throw NoSuchElementException("Flow is empty")
  }
  if (closed) {
    return updateCellSendSlow(segment, index, element, s, waiter, closed)
  }
  if (stressTest != null) {
    systemProperties["stress"] = stressTest
  } else {
    properties.clear()
  }
  if (closed) return
  val value = if (isClosedForReceive) lastConflatedElementWithLongName else currentElementWithAName
  run {
    if (valid) {
      sessionRepository.saveSession(input.userName, input.password)
    } else {
      Single.just(INVALID_SESSION)
    }
  }
}
