package org.polyfrost.polysprint.client

import org.polyfrost.oneconfig.api.config.v1.Config
import org.polyfrost.oneconfig.api.config.v1.annotations.Include

/** Controlled from Admin Tools; the movement hook checks live authority separately. */
object NoJumpDelayConfig : Config("badlion-no-jump-delay.json", "No Jump Delay", Category.COMBAT) {
    @JvmStatic @Include var enabled = false
}
