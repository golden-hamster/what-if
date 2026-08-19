package com.goldenhamster.whatif.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.exception.account.AccountNotFoundException;
import com.goldenhamster.whatif.exception.account.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.account.InsufficientLockedBalanceException;
import com.goldenhamster.whatif.exception.asset.AssetNotFoundException;
import com.goldenhamster.whatif.exception.auth.InvalidLoginException;
import com.goldenhamster.whatif.exception.candle.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.order.InvalidOrderRequestException;
import com.goldenhamster.whatif.exception.order.InvalidOrderStateException;
import com.goldenhamster.whatif.exception.order.OrderNotFoundException;
import com.goldenhamster.whatif.exception.position.OpenPositionAlreadyExistsException;
import com.goldenhamster.whatif.exception.position.OpenPositionNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyClosedException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationOpenPositionExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationPendingOrderExistsException;
import com.goldenhamster.whatif.exception.user.DuplicateUsernameException;
import com.goldenhamster.whatif.exception.user.UserNotFoundException;
import com.goldenhamster.whatif.support.TestTags;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class ExceptionHierarchyTest {

    @Test
    void 중복_username_예외는_conflict_예외로_처리된다() {
        assertThat(new DuplicateUsernameException())
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 로그인_실패_예외는_unauthorized_예외로_처리된다() {
        assertThat(new InvalidLoginException())
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void simulation_생성에_필요한_리소스_예외는_not_found_예외로_처리된다() {
        assertThat(new UserNotFoundException())
                .isInstanceOf(NotFoundException.class);
        assertThat(new AccountNotFoundException())
                .isInstanceOf(NotFoundException.class);
        assertThat(new OrderNotFoundException())
                .isInstanceOf(NotFoundException.class);
        assertThat(new AssetNotFoundException())
                .isInstanceOf(NotFoundException.class);
        assertThat(new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."))
                .isInstanceOf(NotFoundException.class);
        assertThat(new SimulationNotFoundException())
                .isInstanceOf(NotFoundException.class);
        assertThat(new OpenPositionNotFoundException())
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void simulation_중복_생성_예외는_conflict_예외로_처리된다() {
        assertThat(new SimulationAlreadyExistsException())
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 주문_요청_예외는_bad_request_예외로_처리된다() {
        assertThat(new InvalidOrderRequestException("지원하지 않는 레버리지입니다."))
                .isInstanceOf(BadRequestException.class);
        assertThat(new InsufficientBalanceException())
                .isInstanceOf(BadRequestException.class);
        assertThat(new InsufficientLockedBalanceException())
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 열린_포지션_충돌_예외는_conflict_예외로_처리된다() {
        assertThat(new OpenPositionAlreadyExistsException())
                .isInstanceOf(ConflictException.class);
        assertThat(new SimulationOpenPositionExistsException())
                .isInstanceOf(ConflictException.class);
        assertThat(new SimulationPendingOrderExistsException())
                .isInstanceOf(ConflictException.class);
        assertThat(new SimulationAlreadyClosedException())
                .isInstanceOf(ConflictException.class);
        assertThat(new InvalidOrderStateException("대기 중인 지정가 주문만 취소할 수 있습니다."))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 대표_예외는_기본_메시지를_가진다() {
        assertThat(new BadRequestException()).hasMessage("잘못된 요청입니다.");
        assertThat(new UnauthorizedException()).hasMessage("인증이 필요합니다.");
        assertThat(new ForbiddenException()).hasMessage("접근 권한이 없습니다.");
        assertThat(new NotFoundException()).hasMessage("리소스를 찾을 수 없습니다.");
        assertThat(new ConflictException()).hasMessage("리소스 상태가 충돌했습니다.");
    }
}
