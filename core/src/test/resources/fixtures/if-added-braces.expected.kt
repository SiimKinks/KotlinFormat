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
