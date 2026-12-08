import { Component, computed, input, linkedSignal, numberAttribute, output } from '@angular/core';
import { NgComponentOutlet } from '@angular/common';
import { WizardStep } from '../../models/Wizard.models';

@Component({
  selector: 'app-wizard',
  imports: [NgComponentOutlet],
  templateUrl: './wizard.html',
})
export class WizardComponent {
  readonly steps = input.required<readonly WizardStep[]>();

  // Which step to open on. Generic: the parent decides, the wizard only clamps it.
  readonly initialStepIndex = input(0, { transform: numberAttribute });

  // Emitted when goToNextStep() is called on the last step.
  readonly completed = output<void>();

  // Starts at initialStepIndex, stays writable, and re-syncs if the parent changes the input.
  readonly currentStepIndex = linkedSignal(() => {
    const lastIndex = Math.max(this.steps().length - 1, 0);
    return Math.min(Math.max(this.initialStepIndex(), 0), lastIndex);
  });

  readonly currentStepName = computed(() => this.steps()[this.currentStepIndex()]?.id ?? '');
  readonly currentStepComponent = computed(() => this.steps()[this.currentStepIndex()]);

  goToPreviousStep(): void {
    this.currentStepIndex.update((index) => Math.max(0, index - 1));
  }

  goToNextStep(): void {
    const isLastStep = this.currentStepIndex() >= this.steps().length - 1;
    if (isLastStep) {
      this.completed.emit();
    } else {
      this.currentStepIndex.update((index) => index + 1);
    }
  }
}