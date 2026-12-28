import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { App } from './app';
import { ResultMessageDirective } from './shared/directives/result-message.directive';

@Component({
  selector: 'app-result-test-page',
  imports: [ResultMessageDirective],
  template: `
    <h1>Page de test</h1>
    <button type="button" class="trigger" (click)="showResults()">Enregistrer</button>
    <ng-container [appResultMessage]="error()" />
    <ng-container [appResultMessage]="success()" resultKind="success" />
  `,
})
class ResultTestPage {
  readonly error = signal('');
  readonly success = signal('');

  showResults(): void {
    this.error.set('Chargement impossible.');
    this.success.set('Enregistrement terminé.');
  }
}

describe('App', () => {
  it('creates the root component', async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([])],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('displays route results in the fixed area and clears them on dismissal or navigation', async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([{ path: 'resultats', component: ResultTestPage }, { path: '', children: [] }])],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    fixture.detectChanges();
    await router.navigateByUrl('/resultats');
    await fixture.whenStable();

    const root: HTMLElement = fixture.nativeElement;
    root.querySelector<HTMLButtonElement>('.trigger')!.click();
    await fixture.whenStable();

    const results = root.querySelector<HTMLElement>('app-result-messages')!;
    const alert = results.querySelector('[role="alert"]')!;
    const status = results.querySelector('[role="status"]')!;
    expect(alert.textContent).toContain('Chargement impossible.');
    expect(status.textContent).toContain('Enregistrement terminé.');
    expect(root.querySelector('app-result-test-page')?.textContent).toBe('Page de testEnregistrer');
    expect(getComputedStyle(results).position).toBe('fixed');

    alert.querySelector('button')!.click();
    await fixture.whenStable();
    expect(alert.textContent).toBe('');
    expect(status.textContent).toContain('Enregistrement terminé.');

    await router.navigateByUrl('/');
    await fixture.whenStable();
    expect(status.textContent).toBe('');
  });
});
