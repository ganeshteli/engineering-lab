package dev.engineeringlab.core.navigation;

/** Implement this interface to add a module link to the shared navigation bar. */
public interface ModuleNavigationLink {
    String label();
    String href();
    default int order() { return 100; }
}
