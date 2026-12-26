package snownee.jade.api;

/** Compile-time stand-in for the parts of Jade's interface that JadePlugin overrides, not packaged. */
public interface IWailaPlugin {
    default void register(IWailaCommonRegistration registration) {
    }

    default void registerClient(IWailaClientRegistration registration) {
    }
}
