// Общий JavaScript страниц. Элементы, которые что-то делают по клику, помечены атрибутом data-*,
// а клики ловятся на документе — у страниц нет своих обработчиков в разметке:
//   data-annotation         — показать аннотацию книги;
//   data-toggle-favorite    — переключить избранное (списки авторов);
//   data-remove-favorite    — убрать автора из списка избранных;
//   data-open / data-close  — открыть / закрыть модальное окно с таким id;
//   data-confirm            — спросить подтверждение перед отправкой формы;
//   data-auto-submit        — отправить форму, в которой изменился элемент.

// CSRF-токен для POST-запросов в REST API: сервер кладёт его в cookie XSRF-TOKEN
// при отрисовке страницы, а ожидает в заголовке X-XSRF-TOKEN
function getCsrfToken() {
    const prefix = 'XSRF-TOKEN=';
    const row = document.cookie.split('; ').find(part => part.startsWith(prefix));
    return row ? decodeURIComponent(row.substring(prefix.length)) : null;
}

// POST-запрос в REST API с JSON-телом
function postJson(url, body) {
    return fetch(url, {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
            'X-XSRF-TOKEN': getCsrfToken()
        },
        body: JSON.stringify(body)
    });
}

// GET-запрос в REST API с JSON-ответом
function getJson(url) {
    return fetch(url)
        .catch(() => {
            throw new Error('Сервер не отвечает. Попробуйте еще раз.');
        })
        .then(readJson);
}

// Ответ REST API с JSON-телом. Когда сессия истекла (401), уходит на страницу входа,
// а запрос остаётся без ответа: показывать его результат уже некому. Причина отказа
// приходит в теле как error — она и показывается
function readJson(response) {
    if (response.status === 401) {
        window.location.assign('/login');
        return new Promise(() => {});
    }
    if (!response.ok) {
        return response.json()
            .catch(() => null)
            .then(body => {
                throw new Error((body && body.error)
                    || 'Запрос не выполнен (HTTP ' + response.status + '). Попробуйте еще раз.');
            });
    }
    return response.json();
}

// Выводит в элемент одно сообщение. Текст вставляется как текст, а не как HTML:
// в сообщении может оказаться аннотация книги или ошибка импорта
function showText(container, cssClass, text) {
    const block = document.createElement('div');
    block.className = cssClass;
    block.textContent = text;
    container.replaceChildren(block);
}

// Аннотация книги: абзацы разделены пустой строкой, одиночный перенос строки
// сохраняется. Разметка из книги не интерпретируется (защита от XSS)
function showAnnotationText(container, text) {
    const block = document.createElement('div');
    block.className = 'annotation-text';
    text.replace(/\r\n?/g, '\n').trim().split(/\n\s*\n/).forEach(paragraph => {
        const element = document.createElement('p');
        element.textContent = paragraph;
        block.append(element);
    });
    container.replaceChildren(block);
}

// Отмеченность автора в кнопке: класс звезды, подсказка и название для экранного диктора
function setFavoriteState(button, isFavorite) {
    button.classList.toggle('btn-favorite-remove', isFavorite);
    button.classList.toggle('btn-favorite-add', !isFavorite);
    const label = isFavorite ? 'Удалить из избранного' : 'Добавить в избранное';
    button.title = label;
    button.setAttribute('aria-label', label);
}

// Переключает избранное, ответ сервера — {isFavorite: boolean}
function toggleFavoriteRequest(button) {
    return postJson('/api/favorite-authors/toggle-by-id', {
        bookAuthorId: Number(button.dataset.authorId),
        fullName: button.dataset.fullName || ''
    }).then(readJson);
}

// Клик по звёздочке в списках авторов: состояние меняется сразу, а ответ сервера его подтверждает.
// При ошибке звезд возвращается прежнее состояние
function toggleFavorite(button) {
    const wasFavorite = button.classList.contains('btn-favorite-remove');
    setFavoriteState(button, !wasFavorite);
    button.disabled = true;

    toggleFavoriteRequest(button)
        .then(data => setFavoriteState(button, data.isFavorite === true))
        .catch(error => {
            console.error('Ошибка при переключении избранного:', error);
            setFavoriteState(button, wasFavorite);
            alert('Ошибка при изменении статуса избранного. Попробуйте еще раз.');
        })
        .finally(() => {
            button.disabled = false;
        });
}

// Клик по золотой звёздочке в списке избранных: строка автора исчезает. Когда автор
// в списке остался (ответ isFavorite) или список опустел целиком — страница перечитывается:
// ей нужно показать сообщение «нет избранных авторов»
function removeFavorite(button) {
    button.disabled = true;

    toggleFavoriteRequest(button)
        .then(data => {
            if (data.isFavorite === true) {
                window.location.reload();
                return;
            }
            const item = button.closest('.author-item');
            if (item) {
                item.remove();
            }
            const list = document.querySelector('.authors-list-container-single');
            if (list && list.children.length === 0) {
                window.location.reload();
            }
        })
        .catch(error => {
            console.error('Ошибка при удалении из избранного:', error);
        })
        .finally(() => {
            button.disabled = false;
        });
}

// Аннотация книги: окно открывается сразу, а текст приходит запросом
function showAnnotation(button) {
    const bookId = button.dataset.bookId;
    if (!bookId) {
        alert('Ошибка: ID книги не найден');
        return;
    }

    const content = document.getElementById('annotationContent');
    openModal('annotationModal');
    showText(content, 'loading', 'Загрузка аннотации...');

    getJson('/api/books/annotation?bookId=' + encodeURIComponent(bookId))
        .then(data => {
            if (data.error) {
                showText(content, 'error-message', data.error);
            } else if (data.message) {
                showText(content, 'info-message', data.message);
            } else if (data.annotation) {
                showAnnotationText(content, data.annotation);
            } else {
                showText(content, 'info-message', 'Аннотация не найдена');
            }
        })
        .catch(error => {
            console.error('Ошибка при загрузке аннотации:', error);
            showText(content, 'error-message', error.message);
        });
}

// Модальное окно: id элемента лежит в data-open / data-close у кнопок страницы
function openModal(id) {
    const modal = document.getElementById(id);
    if (!modal) {
        return;
    }
    modal.style.display = 'block';
    // Фокус — первому полю, если в окне есть форма (в окне аннотации полей нет)
    const field = modal.querySelector('input:not([type="hidden"]), select, textarea');
    if (field) {
        field.focus();
    }
}

function closeModal(id) {
    const modal = document.getElementById(id);
    if (modal) {
        modal.style.display = 'none';
    }
}

// Что делает клик по элементу с атрибутом
const CLICK_ACTIONS = new Map([
    ['data-annotation', showAnnotation],
    ['data-toggle-favorite', toggleFavorite],
    ['data-remove-favorite', removeFavorite],
    ['data-open', element => openModal(element.dataset.open)],
    ['data-close', element => closeModal(element.dataset.close)]
]);

document.addEventListener('click', function(event) {
    if (!(event.target instanceof Element)) {
        return;
    }
    for (const [attribute, action] of CLICK_ACTIONS) {
        const element = event.target.closest('[' + attribute + ']');
        if (element) {
            action(element);
            return;
        }
    }
    // Клик по полупрозрачному фону закрывает открытое окно
    if (event.target.classList.contains('modal')) {
        closeModal(event.target.id);
    }
});

// Кнопки с подтверждением: форма уходит только после согласия
document.addEventListener('click', function(event) {
    const button = event.target instanceof Element
        ? event.target.closest('[data-confirm]')
        : null;
    if (button && !window.confirm(button.dataset.confirm)) {
        event.preventDefault();
    }
});

// Выбор в списке или ввод с data-auto-submit отправляют свою форму
document.addEventListener('change', function(event) {
    if (event.target instanceof Element && event.target.matches('[data-auto-submit]')) {
        event.target.form.submit();
    }
});

// Размер файла приходит из шаблона в килобайтах; тысячи отделяются пробелом
const FILE_SIZE_FORMAT = new Intl.NumberFormat('ru-RU');

document.addEventListener('DOMContentLoaded', function() {
    document.querySelectorAll('.book-file-size[data-size]').forEach(function(element) {
        const formatted = element.querySelector('.formatted-size');
        if (formatted) {
            const size = Number(element.dataset.size);
            formatted.textContent = Number.isInteger(size)
                ? FILE_SIZE_FORMAT.format(size)
                : element.dataset.size;
        }
    });
});
