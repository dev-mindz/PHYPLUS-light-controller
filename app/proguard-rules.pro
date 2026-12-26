# No reflection-based libraries in use; defaults are sufficient.

# Leave out Kotlin's runtime null checks on parameters (also inside the libraries): the compiler has
# already checked every call, only Java or reflection could pass a null. Smaller and a bit faster.
-processkotlinnullchecks remove
