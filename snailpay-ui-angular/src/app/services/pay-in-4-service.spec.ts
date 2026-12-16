import { TestBed } from '@angular/core/testing';

import { PayIn4Service } from './pay-in-4-service';

describe('PayIn4Service', () => {
  let service: PayIn4Service;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(PayIn4Service);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });
});
