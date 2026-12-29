// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.util.Log

/** Debug proof only. Callers supply fixed lifecycle labels, never touch positions or notification data. */
internal fun lockProof(event: String) { Log.i("ShadeLockProof", event) }
