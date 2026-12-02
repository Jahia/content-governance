import {configure} from '@testing-library/dom';

// waitFor gives up after 1 s by default: on a loaded machine (the Maven build next to a Jahia import), a hook's
// answer took longer and two tests failed once. waitFor returns as soon as its condition holds, so a passing
// test takes no longer.
configure({asyncUtilTimeout: 5000});
