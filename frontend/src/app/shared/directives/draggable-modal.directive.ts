import { afterNextRender, DestroyRef, Directive, ElementRef, inject } from '@angular/core';

@Directive({
  selector: '[appDraggableModal]',
  host: {
    '(pointerdown)': 'startDrag($event)',
    '(pointermove)': 'moveDrag($event)',
    '(pointerup)': 'endDrag($event)',
    '(pointercancel)': 'endDrag($event)',
    '(lostpointercapture)': 'endDrag($event)',
  },
})
export class DraggableModalDirective {
  private readonly modal = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly destroyRef = inject(DestroyRef);
  private x = 0;
  private y = 0;
  private drag?: { pointerId: number; pointerOffsetX: number; pointerOffsetY: number };

  constructor() {
    afterNextRender(() => {
      const backdrop = this.modal.parentElement;
      if (backdrop && typeof ResizeObserver !== 'undefined') {
        const observer = new ResizeObserver(() => this.positionModal(this.x, this.y));
        observer.observe(this.modal);
        observer.observe(backdrop);
        this.destroyRef.onDestroy(() => observer.disconnect());
      }
    });
  }

  protected startDrag(event: PointerEvent): void {
    const target = event.target;
    if (event.isPrimary && event.button === 0 && !this.drag && target instanceof Element &&
        target.closest('[data-modal-drag-handle]') &&
        !target.closest('button, a[href], input, select, textarea, [contenteditable]')) {
      this.modal.setPointerCapture(event.pointerId);
      this.drag = {
        pointerId: event.pointerId,
        pointerOffsetX: event.clientX - this.x,
        pointerOffsetY: event.clientY - this.y,
      };
      this.modal.classList.add('is-modal-dragging');
      event.preventDefault();
    }
  }

  protected moveDrag(event: PointerEvent): void {
    if (this.drag?.pointerId === event.pointerId) {
      this.positionModal(event.clientX - this.drag.pointerOffsetX, event.clientY - this.drag.pointerOffsetY);
    }
  }

  protected endDrag(event: PointerEvent): void {
    if (this.drag?.pointerId === event.pointerId) {
      this.drag = undefined;
      this.modal.classList.remove('is-modal-dragging');
    }
  }

  private positionModal(x: number, y: number): void {
    const backdrop = this.modal.parentElement;
    if (backdrop) {
      const bounds = backdrop.getBoundingClientRect();
      const rect = this.modal.getBoundingClientRect();
      const minX = this.x + bounds.left - rect.left;
      const maxX = this.x + bounds.right - rect.right;
      const minY = this.y + bounds.top - rect.top;
      const maxY = this.y + bounds.bottom - rect.bottom;
      const nextX = Math.max(minX, Math.min(x, maxX));
      const nextY = Math.max(minY, Math.min(y, maxY));
      if (nextX !== this.x || nextY !== this.y) {
        this.x = nextX;
        this.y = nextY;
        this.modal.style.translate = this.x || this.y ? `${this.x}px ${this.y}px` : '';
      }
    }
  }
}
