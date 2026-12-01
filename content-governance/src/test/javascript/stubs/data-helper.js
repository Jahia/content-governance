// @jahia/data-helper brings its own copy of React, whose hooks fail under the React of the tests. Unit tests
// read no node: a check never answers, as while it loads.
export const useNodeChecks = () => ({checksResult: undefined, loading: true});
