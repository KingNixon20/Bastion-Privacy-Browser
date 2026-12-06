package com.example.privacy

object PrivacyScripts {
    val antiFingerprintJs: String = """
        (function() {
            try {
                if (window.__bastionShieldApplied) return;
                window.__bastionShieldApplied = true;

                // Signal Do Not Track & Global Privacy Control
                Object.defineProperty(navigator, 'doNotTrack', { get: function() { return '1'; }, configurable: true });
                Object.defineProperty(navigator, 'globalPrivacyControl', { get: function() { return true; }, configurable: true });

                // Clamp hardware identifiers
                Object.defineProperty(navigator, 'hardwareConcurrency', { get: function() { return 4; }, configurable: true });
                if ('deviceMemory' in navigator) {
                    Object.defineProperty(navigator, 'deviceMemory', { get: function() { return 4; }, configurable: true });
                }

                // Neutralize Battery Status API fingerprinting
                if (navigator.getBattery) {
                    navigator.getBattery = function() {
                        return Promise.reject(new Error('Blocked by Bastion Privacy Shield'));
                    };
                }

                // Mask WebGL vendor/renderer strings
                if (window.WebGLRenderingContext) {
                    var origGetParam = WebGLRenderingContext.prototype.getParameter;
                    WebGLRenderingContext.prototype.getParameter = function(param) {
                        if (param === 37445) return 'Bastion Generic Vendor';
                        if (param === 37446) return 'Bastion Generic Renderer';
                        return origGetParam.apply(this, arguments);
                    };
                }

                // Prevent window.name cross-site tracking residue
                if (window.name && window.name.length > 0) {
                    window.name = '';
                }
            } catch (e) {}
        })();
    """.trimIndent()
}
