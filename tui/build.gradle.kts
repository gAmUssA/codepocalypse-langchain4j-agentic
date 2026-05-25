// The audience-visible interface (§7) as a pure-JDK abstraction + a console
// implementation that always works. The TamboUI implementation is isolated in
// :tui-tamboui so a snapshot hiccup can never break the core demo build.
plugins { `java-library` }
