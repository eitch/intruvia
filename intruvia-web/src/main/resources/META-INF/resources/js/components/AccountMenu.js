// SPDX-License-Identifier: AGPL-3.0-only
export default class AccountMenu {
    constructor(root, manageButton) {
        this.root = root;
        this.trigger = root.querySelector('summary');
        this.manageButton = manageButton;
        this.document = globalThis.document;
        this.handleOutsideInteraction = (event) => {
            if (this.root.open && !this.root.contains(event.target)) this.close();
        };
        this.handleKeyDown = (event) => {
            if (event.key !== 'Escape' || !this.root.open) return;
            event.preventDefault();
            this.close({restoreFocus: true});
        };
        this.document.addEventListener('pointerdown', this.handleOutsideInteraction, true);
        this.document.addEventListener('click', this.handleOutsideInteraction);
        this.document.addEventListener('keydown', this.handleKeyDown);
    }

    close({restoreFocus = false} = {}) {
        if (!this.root.open) return;
        this.root.open = false;
        if (restoreFocus && this.trigger.isConnected) this.trigger.focus();
    }

    setActive(active) {
        if (active) {
            this.root.dataset.page = 'admin';
            this.manageButton.setAttribute('aria-current', 'page');
        } else {
            delete this.root.dataset.page;
            this.manageButton.removeAttribute('aria-current');
        }
    }

    destroy() {
        this.close();
        this.document.removeEventListener('pointerdown', this.handleOutsideInteraction, true);
        this.document.removeEventListener('click', this.handleOutsideInteraction);
        this.document.removeEventListener('keydown', this.handleKeyDown);
    }
}