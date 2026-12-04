import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { EMPTY } from 'rxjs';

import { DiceTable } from './dice-table';
import { GameService } from '../../../core/services/game';

describe('DiceTable', () => {
  let component: DiceTable;
  let fixture: ComponentFixture<DiceTable>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DiceTable],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: GameService,
          useValue: {
            connect: () => () => {},
            getState: () => EMPTY,
            placeBet: () => EMPTY,
            clearBets: () => EMPTY,
            markReady: () => EMPTY,
            dealNow: () => EMPTY,
            stopGame: () => EMPTY,
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(DiceTable);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('highlights winning dice spots when result arrives', () => {
    component.myUserId.set(7);
    component.state.set({
      roomId: 2,
      gameType: 'DICE',
      phase: 'RESULT',
      roundNumber: 1,
      phaseEndsAt: Date.now() + 8000,
      resultMillis: 10_000,
      serverTime: Date.now(),
      minBet: 10,
      maxBet: 5000,
      roll: { d1: 2, d2: 3, d3: 4, total: 9, triple: false, size: 'SMALL' },
      seats: [],
      history: [],
      message: 'Rolled 9',
    });

    expect(component.isWinner('SMALL')).toBe(true);
    expect(component.isWinner('ODD')).toBe(true);
    expect(component.isWinner('TOTAL_9')).toBe(true);
    expect(component.isWinner('SINGLE_4')).toBe(true);
    expect(component.isWinner('BIG')).toBe(false);
    expect(component.isWinner('ANY_TRIPLE')).toBe(false);
  });
});
