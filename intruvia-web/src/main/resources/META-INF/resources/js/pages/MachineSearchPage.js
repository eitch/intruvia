// SPDX-License-Identifier: AGPL-3.0-only
import IpSearchPage from './IpSearchPage.js';

export default class MachineSearchPage extends IpSearchPage {
    constructor(root, onSessionEnded) {
        super(root, onSessionEnded, {machineSearch: true});
    }
}
