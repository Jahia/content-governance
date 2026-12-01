import React from 'react';

/**
 * Whether a check found something in the section of the drawer that holds a component, from the count of the
 * section. A list of recommendations that is empty then says nothing, rather than "Nothing to improve" above a
 * finding of another check. Example: Content holds the failed check `geo.dateModified` of the GEO score, and no
 * finding of the page check.
 */
export const SectionFindingsContext = React.createContext(false);
