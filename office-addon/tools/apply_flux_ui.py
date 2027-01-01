#!/usr/bin/env python3
"""Apply Flux-owned mobile editor chrome to a generated, source-matched engine."""
import pathlib
import shutil
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
PALETTE = ("fluxSurface", "fluxContainer", "fluxContainerHigh", "fluxOnSurface",
           "fluxOnMuted", "fluxPrimary", "fluxOnPrimary", "fluxPrimaryContainer",
           "fluxOnPrimaryContainer", "fluxOutline")

def replace_once(text, old, new):
    if text.count(old) != 1:
        raise RuntimeError("Unexpected upstream UI structure: " + old[:100])
    return text.replace(old, new, 1)

def apply(output):
    dist = output / "assets/dist"
    for name in ("flux-office.css", "flux-office.js"):
        shutil.copyfile(ROOT / "ui" / name, dist / name)
    shutil.copyfile(ROOT / "ui" / "MATERIAL-ICONS-LICENSE.txt", output / "assets/MATERIAL-ICONS-LICENSE.txt")
    with (output / "assets/notice.txt").open("a") as notices:
        notices.write("\nGoogle Material Design Icons (Rounded 24px), Copyright Google LLC, Apache-2.0. Source: https://github.com/google/material-design-icons. License: MATERIAL-ICONS-LICENSE.txt.\n")
    html = dist / "cool.html"
    text = html.read_text()
    text = replace_once(text, '<link rel="stylesheet" href="branding.css" />',
                        '<link rel="stylesheet" href="branding.css" />\n<link rel="stylesheet" href="flux-office.css" />')
    text = replace_once(text, '<script src="bundle.js" defer></script>',
                        '<script src="bundle.js" defer></script>\n<script src="flux-office.js" defer></script>')
    html.write_text(text)
    lo = output / "java/org/libreoffice/androidlib/LOActivity.java"
    text = lo.read_text()
    text = replace_once(text, '    private boolean isDarkMode() {',
        '    private boolean isDarkMode() {\n'
        '        if (getIntent().hasExtra("fluxDark")) return getIntent().getBooleanExtra("fluxDark", false);')
    text = replace_once(text, 'boolean lightMode = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_YES) == 0;',
                        'boolean lightMode = !isDarkMode();')
    text = replace_once(text, '        setContentView(R.layout.lolib_activity_main);',
        '        setContentView(R.layout.lolib_activity_main);\n'
        '        if (getIntent().hasExtra("fluxSurface")) {\n'
        '            int surface = getIntent().getIntExtra("fluxSurface", 0);\n'
        '            getWindow().getDecorView().setBackgroundColor(surface);\n'
        '            getWindow().setStatusBarColor(surface);\n'
        '            getWindow().setNavigationBarColor(surface);\n'
        '        }')
    text = replace_once(text, '            mWebView = (COWebView) findViewById(R.id.browser);',
        '            mWebView = (COWebView) findViewById(R.id.browser);\n'
        '            if (getIntent().hasExtra("fluxSurface"))\n'
        '                mWebView.setBackgroundColor(getIntent().getIntExtra("fluxSurface", 0));')
    old = """                    mlp.leftMargin = insets.left;
                    mlp.topMargin = insets.top;
                    mlp.rightMargin = insets.right;
                    mlp.bottomMargin = insets.bottom;
                    v.setLayoutParams(mlp);"""
    new = """                    if (mlp.leftMargin != insets.left || mlp.topMargin != insets.top ||
                            mlp.rightMargin != insets.right || mlp.bottomMargin != insets.bottom) {
                        mlp.leftMargin = insets.left;
                        mlp.topMargin = insets.top;
                        mlp.rightMargin = insets.right;
                        mlp.bottomMargin = insets.bottom;
                        v.setLayoutParams(mlp);
                    }"""
    text = replace_once(text, old, new)
    # The signed entrypoint shares the Flux Docs task; closing the editor
    # must never remove the base activity or its document navigation stack.
    if text.count("finishAndRemoveTask") != 5:
        raise RuntimeError("Unexpected upstream editor close lifecycle")
    text = text.replace("finishAndRemoveTask", "finish")
    colors = ', '.join('"' + key + '"' for key in PALETTE)
    inject = ('        if (isDocEditable && getIntent().getBooleanExtra("fluxDirectEdit", false))\n'
              '            finalUrlToLoad += "&fluxDirectEdit=1";\n'
              '        String fluxTitle = getIntent().getStringExtra("fluxTitle");\n'
              '        if (fluxTitle != null) finalUrlToLoad += "&fluxTitle=" + Uri.encode(fluxTitle);\n'
              '        for (String key : new String[]{' + colors + '}) {\n'
              '            if (getIntent().hasExtra(key)) {\n'
              '                int rgb = getIntent().getIntExtra(key, 0) & 0xFFFFFF;\n'
              '                finalUrlToLoad += "&" + key + "=" + String.format(Locale.ROOT, "%06x", rgb);\n'
              '            }\n'
              '        }\n\n'
              '        // load the page\n'
              '        mWebView.loadUrl(finalUrlToLoad);')
    text = replace_once(text, '        // load the page\n        mWebView.loadUrl(finalUrlToLoad);', inject)

    # The new editor chrome is actual Android layout, with the original
    # COWebView as a weighted child. Inset the whole native root, not only
    # the web surface, so the contextual bar stays above the keyboard.
    text = replace_once(text, "        setContentView(R.layout.lolib_activity_main);",
                        "        setContentView(R.layout.flux_native_editor);")
    text = replace_once(text, "    private volatile COWebView mWebView = null;",
                        "    private volatile COWebView mWebView = null;\n    private FluxNativeChrome mFluxChrome;")
    text = replace_once(text, "            mWebView = (COWebView) findViewById(R.id.browser);",
                        "            mWebView = (COWebView) findViewById(R.id.browser);\n"
                        "            if (mFluxChrome != null) mFluxChrome.stop();\n"
                        "            mFluxChrome = new FluxNativeChrome(this, mWebView);")
    text = replace_once(text, "                mWebView.setOnApplyWindowInsetsListener((v, windowInsets) -> {",
                        "                findViewById(R.id.flux_native_root).setOnApplyWindowInsetsListener((v, windowInsets) -> {")
    inset_old = """                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
                    if (mlp.leftMargin != insets.left || mlp.topMargin != insets.top ||
                            mlp.rightMargin != insets.right || mlp.bottomMargin != insets.bottom) {
                        mlp.leftMargin = insets.left;
                        mlp.topMargin = insets.top;
                        mlp.rightMargin = insets.right;
                        mlp.bottomMargin = insets.bottom;
                        v.setLayoutParams(mlp);
                    }"""
    inset_new = """                    if (v.getPaddingLeft() != insets.left || v.getPaddingTop() != insets.top ||
                            v.getPaddingRight() != insets.right || v.getPaddingBottom() != insets.bottom) {
                        v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                    }"""
    text = replace_once(text, inset_old, inset_new)
    text = replace_once(text, "                mWebView.requestApplyInsets();",
                        "                findViewById(R.id.flux_native_root).requestApplyInsets();")
    text = replace_once(text, "        mWebView.loadUrl(finalUrlToLoad);",
                        "        mWebView.loadUrl(finalUrlToLoad);\n        if (mFluxChrome != null) mFluxChrome.start();")
    text = replace_once(text, "        super.onResume();",
                        "        super.onResume();\n        if (mFluxChrome != null) mFluxChrome.start();")
    text = replace_once(text, "    protected void onPause() {",
                        "    protected void onPause() {\n        if (mFluxChrome != null) mFluxChrome.stop();")
    text = replace_once(text, "    protected void onDestroy() {",
                        "    protected void onDestroy() {\n        if (mFluxChrome != null) mFluxChrome.stop();")
    lo.write_text(text)

if __name__ == "__main__":
    apply(pathlib.Path(sys.argv[1]))
