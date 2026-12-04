# M2-T20b · PDF export bookmarks

Added a filter for the existing depth-first PDF outline. It maps destinations to final output page indices and keeps
a heading if it has a retained descendant. It drops branches with no remaining destinations. M2-T20 still needs to
pass the source page map and write the resulting bookmarks to the output PDF.

Four standalone JVM tests cover reordered destinations, retained ancestor headings, omitted branches, and empty
output. The baseline Android Gradle check could not find Android 37.2 in the local SDK.
